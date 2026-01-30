buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // ❌ aquí sí pones la versión del plugin
        classpath("com.google.gms:google-services:4.4.0") // o la última versión estable
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
}
