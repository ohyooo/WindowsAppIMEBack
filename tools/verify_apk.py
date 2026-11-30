"""Check an APK's compatibility contract before any CI or release signing."""

import argparse
import csv
from pathlib import Path
import os
import re
import subprocess
import sys
import tempfile
import zipfile

PACKAGE = "com.ohyooo.waimeback"
SCOPE = "com.microsoft.rdc.androidx"
ENTRY = {"modern": "ModernModule", "legacy": "Module"}
META = "META-INF/xposed/"
DEX = re.compile(r"classes(?:[2-9]|[1-9][0-9]+)?\.dex\Z")


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def invoke(*args):
    return subprocess.check_output([str(arg) for arg in args], text=True)


def tiny_text(apk, entry):
    require(apk.getinfo(entry).file_size <= 1024, f"invalid size: {entry}")
    return apk.read(entry).decode("utf-8").splitlines()


def inspect_zip(apk, variant):
    names = apk.namelist()
    require(len(names) == len(set(names)), "duplicate ZIP entry")
    require("AndroidManifest.xml" in names and "resources.arsc" in names, "missing Android resources")
    dex = [name for name in names if DEX.fullmatch(name)]
    require("classes.dex" in dex, "missing main DEX")
    modern = {
        META + "scope.list",
        META + "java_init.list",
        META + "module.prop",
    }
    if variant == "modern":
        require(modern <= set(names) and "assets/xposed_init" not in names, "mixed or missing Xposed metadata")
        require(tiny_text(apk, META + "scope.list") == [SCOPE], "modern scope must contain Windows App only")
        require(tiny_text(apk, META + "java_init.list") == [f"{PACKAGE}.{ENTRY[variant]}"], "wrong modern entry point")
        require(
            sorted(tiny_text(apk, META + "module.prop")) ==
            sorted(["minApiVersion=102", "targetApiVersion=102", "staticScope=true"]),
            "wrong Xposed API level or dynamic modern scope",
        )
    else:
        require(not any(name.startswith(META) for name in names), "modern metadata in legacy APK")
        require(tiny_text(apk, "assets/xposed_init") == [f"{PACKAGE}.{ENTRY[variant]}"], "wrong legacy entry point")
    return dex


def inspect_badging(aapt, apk):
    badging = invoke(aapt, "dump", "badging", apk)
    require(re.search(rf"(?m)^package: name='{re.escape(PACKAGE)}' versionCode='[1-9][0-9]*' versionName='[0-9]+\.[0-9]+\.[0-9]+'", badging), "wrong APK package or version")
    require(re.search(r"(?m)^sdkVersion:'29'$", badging), "changed minimum SDK")
    require(re.search(r"(?m)^targetSdkVersion:'36'$", badging), "changed target SDK")
    require(not re.search(r"(?m)^launchable-activity:", badging), "unexpected launcher activity")


def resource_blocks(text, resource):
    blocks = re.split(r"(?m)(?=^\s*resource 0x[0-9a-fA-F]+ )", text)
    return [
        block for block in blocks
        if re.search(rf"(?m)^\s*resource 0x[0-9a-fA-F]+ {re.escape(resource)}\b", block)
    ]


def inspect_locales(resources):
    catalog = Path(__file__).resolve().parent.parent / "i18n/windows-app.tsv"
    with catalog.open(encoding="utf-8", newline="") as stream:
        locales = [row[0] for row in csv.reader(stream, delimiter="\t")]
    require(len(locales) == len(set(locales)) and "en" in locales, "invalid translation catalog")
    descriptions = resource_blocks(resources, "string/module_description")
    require(len(descriptions) == 1, "missing or duplicated module description resource")
    configs = re.findall(r"(?m)^\s*\(([^)]*)\)\s", descriptions[0])
    found = {item.replace("-r", "-") or "en" for item in configs}
    require(found == set(locales), "missing or unexpected localized module descriptions")


def inspect_legacy(aapt2, apk, resources):
    manifest = invoke(aapt2, "dump", "xmltree", "--file", "AndroidManifest.xml", apk)
    metadata = re.split(r"(?m)(?=^\s*E: meta-data\b)", manifest)
    def tag(name):
        candidates = [block for block in metadata if re.search(rf'\bname\(0x[0-9a-fA-F]+\)="{name}"', block)]
        require(len(candidates) == 1, f"missing or duplicated legacy {name} metadata")
        return candidates[0]

    require(re.search(r"\bvalue\(0x[0-9a-fA-F]+\)=true\b", tag("xposedmodule")), "legacy module is not marked enabled")
    require(re.search(r"\bvalue\(0x[0-9a-fA-F]+\)=82\b", tag("xposedminversion")), "wrong legacy Xposed API level")
    declared = tag("xposedscope")
    scoped = resource_blocks(resources, "array/xposed_scope")
    require(len(scoped) == 1, "missing or duplicated scope resource")
    address = re.search(r"resource (0x[0-9a-fA-F]+) array/xposed_scope\b", scoped[0]).group(1)
    require(re.search(rf"\bresource\(0x[0-9a-fA-F]+\)=@{address}\b", declared), "legacy manifest points at a different scope resource")
    entries = re.findall(r'"([^"\n]+)"', scoped[0])
    require(entries == [SCOPE], "legacy scope must contain Windows App only")


def inspect_dex(dexdump, apk, names, variant):
    definitions = set()
    with tempfile.TemporaryDirectory(prefix="waimeback-apk-") as dest:
        for name in names:
            target = Path(dest, name)
            with apk.open(name) as source, target.open("wb") as dest_file:
                while chunk := source.read(1 << 20):
                    dest_file.write(chunk)
            dis = invoke(dexdump, "-l", "plain", target)
            descriptors = set(re.findall(r"(?m)^\s*Class descriptor\s*:\s*'([^']+)'", dis))
            require(descriptors, f"could not find DEX definitions in {name}")
            definitions.update(descriptors)
    prefix = "L" + PACKAGE.replace(".", "/") + "/"
    require(prefix + ENTRY[variant] + ";" in definitions, "Xposed entry class not defined in DEX")
    other = ENTRY["legacy" if variant == "modern" else "modern"]
    require(prefix + other + ";" not in definitions, "wrong variant entry class also packaged")
    banned = ("Lde/robv/android/xposed/", "Lio/github/libxposed/api/", "Landroid/")
    require(not any(name.startswith(banned) for name in definitions), "packaged compile-only Xposed API or test Android stub")
    require(prefix + "RulesTest;" not in definitions and prefix + "BridgeTest;" not in definitions, "packaged host tests")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("variant", choices=ENTRY)
    parser.add_argument("apk", type=Path)
    args = parser.parse_args()
    android = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT")
    require(android, "set ANDROID_HOME or ANDROID_SDK_ROOT to an Android SDK")
    bt = Path(android, "build-tools", os.environ.get("ANDROID_BUILD_TOOLS", "37.0.0"))
    with zipfile.ZipFile(args.apk) as package:
        dex = inspect_zip(package, args.variant)
        inspect_badging(bt / "aapt", args.apk)
        resources = invoke(bt / "aapt2", "dump", "resources", args.apk)
        inspect_locales(resources)
        if args.variant == "legacy":
            inspect_legacy(bt / "aapt2", args.apk, resources)
        inspect_dex(bt / "dexdump", package, dex, args.variant)
    print(f"Verified {args.variant} APK contract")


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError, zipfile.BadZipFile, subprocess.CalledProcessError) as exc:
        print(f"APK contract error: {exc}", file=sys.stderr)
        sys.exit(1)
