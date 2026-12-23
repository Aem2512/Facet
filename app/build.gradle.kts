// Built inside the COUI17 checkout (see .github/workflows/build.yml): plugin and library
// versions come from its gradle/libs.versions.toml.
plugins {
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeCompiler)
}

android {
    namespace = "com.facet.band"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.facet.band"
        minSdk = 31
        targetSdk = 35
        versionCode = 14
        versionName = "1.3.0-beta.10"
    }
    buildTypes {
        release {
            // Left unsigned here: the build runs third-party code (COUI17), so the private key is
            // only used in a separate CI job that runs nothing but apksigner.
            isMinifyEnabled = false
        }
    }
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
    buildFeatures {
        compose = true
    }
    androidResources {
        noCompress += listOf("bin", "ttf")
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":coui-patterns"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
}
