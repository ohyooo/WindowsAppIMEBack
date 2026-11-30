buildscript {
    repositories {
        mavenCentral()
    }
    dependencies {
        // AGP 9.5 defaults to KGP 2.2.10. Use the JVM-25-compatible compiler
        // without applying a separate Kotlin Android plugin.
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.4.21")
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
}
