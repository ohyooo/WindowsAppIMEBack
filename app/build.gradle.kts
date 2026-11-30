import com.android.build.api.variant.HostTestBuilder
import javax.inject.Inject
import org.gradle.process.ExecOperations
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
}

val javaLevel = providers.fileContents(rootProject.layout.projectDirectory.file(".java-version"))
    .asText.map { it.trim().toInt() }.get()
check(JavaVersion.current() == JavaVersion.toVersion(javaLevel)) {
    "Run Gradle using JDK $javaLevel (set JAVA_HOME or the Gradle JDK in Android Studio)."
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(javaLevel))
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.fromTarget(javaLevel.toString()))
    }
}

android {
    namespace = "com.ohyooo.waimeback"
    compileSdk {
        version = release(libs.versions.compile.sdk.get().toInt()) {
            minorApiLevel = libs.versions.compile.minor.get().toInt()
        }
    }
    buildToolsVersion = libs.versions.build.tools.get()

    defaultConfig {
        applicationId = "com.ohyooo.waimeback"
        minSdk = libs.versions.min.sdk.get().toInt()
        targetSdk = libs.versions.target.sdk.get().toInt()
        versionCode = 2
        versionName = "0.2.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(javaLevel)
        targetCompatibility = JavaVersion.toVersion(javaLevel)
    }

    flavorDimensions += "hookApi"
    productFlavors {
        create("modern") { dimension = "hookApi" }
        create("legacy") { dimension = "hookApi" }
    }

    sourceSets.named("test") {
        kotlin.directories.add("src/test/stubs/kotlin")
    }
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
    buildTypes.named("release") {
        // LSPosed discovers external entry points declared in metadata, not in the manifest.
        // The previous D8 build didn't shrink or obfuscate them.
        optimization { enable = false }
        // Signing stays outside the build, using the existing isolated CI/release steps.
        signingConfig = null
    }
}

abstract class GenerateLocales : DefaultTask() {
    @get:InputFile @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val generator: RegularFileProperty

    @get:InputFile @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val catalog: RegularFileProperty

    @get:OutputDirectory
    abstract val kotlinOutput: DirectoryProperty

    @get:OutputDirectory
    abstract val resourceOutput: DirectoryProperty

    @get:Inject
    abstract val execOperations: ExecOperations

    @TaskAction
    fun generate() {
        execOperations.exec {
            commandLine(
                "python3", generator.get().asFile,
                "--catalog", catalog.get().asFile,
                "--kotlin-output", kotlinOutput.get().asFile,
                "--resource-output", resourceOutput.get().asFile,
            )
        }
    }
}

androidComponents {
    beforeVariants(selector().withBuildType("release")) { variant ->
        variant.hostTests.getValue(HostTestBuilder.UNIT_TEST_TYPE).enable = true
    }

    onVariants { variant ->
        val taskName = "generate" + variant.name.replaceFirstChar(Char::uppercaseChar) + "Locales"
        val generateLocales = tasks.register<GenerateLocales>(taskName) {
            generator.set(rootProject.layout.projectDirectory.file("tools/locales.py"))
            catalog.set(rootProject.layout.projectDirectory.file("i18n/windows-app.tsv"))
        }
        requireNotNull(variant.sources.kotlin)
            .addGeneratedSourceDirectory(generateLocales, GenerateLocales::kotlinOutput)
        requireNotNull(variant.sources.res)
            .addGeneratedSourceDirectory(generateLocales, GenerateLocales::resourceOutput)
    }
}

dependencies {
    // Neither API belongs in an APK. tools/setup-ci.sh preserves their pinned,
    // checksummed download and gives each flavor only its own API.
    add("modernCompileOnly", files(providers.environmentVariable("LIBXPOSED_API_JAR")
        .orElse(rootProject.layout.projectDirectory.file("build/hook-api/libxposed.jar").asFile.path)))
    add("legacyCompileOnly", files(providers.environmentVariable("XPOSED_API_JAR")
        .orElse(rootProject.layout.projectDirectory.file("build/hook-api/xposed.jar").asFile.path)))
    testImplementation(libs.junit)
}
