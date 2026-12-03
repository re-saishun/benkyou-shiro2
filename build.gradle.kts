allprojects {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
        ivy {
            url = uri("https://github.com/k2-fsa/sherpa-onnx/releases/download")
            patternLayout {
                artifact("v[revision]/[module]-[revision].[ext]")
            }
            metadataSources {
                artifact()
            }
            content {
                includeModule("com.k2fsa.sherpa", "sherpa-onnx")
            }
        }
    }
}

plugins {
    kotlin("multiplatform") apply false
    kotlin("plugin.compose") apply false
    kotlin("plugin.serialization") apply false
    kotlin("android") apply false
    id("com.android.application") apply false
    id("com.android.library") apply false
    id("org.jetbrains.compose") apply false
    id("org.jetbrains.compose.hot-reload") apply false
    alias(libs.plugins.build.config) apply false
    alias(libs.plugins.secrets) apply false
    id("com.mikepenz.aboutlibraries.plugin") apply false
}
