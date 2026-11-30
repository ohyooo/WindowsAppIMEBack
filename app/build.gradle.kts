import com.android.build.api.variant.HostTestBuilder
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

androidComponents {
    beforeVariants(selector().withBuildType("release")) { variant ->
        variant.hostTests.getValue(HostTestBuilder.UNIT_TEST_TYPE).enable = true
    }
}

dependencies {
    add("modernCompileOnly", libs.modern.hook.api)
    add("legacyCompileOnly", libs.legacy.hook.api)
    testImplementation(libs.junit)
}
