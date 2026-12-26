import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val signingPropsFile = file("signing/signing.properties")
val signingProps = Properties().apply {
    if (signingPropsFile.exists()) {
        signingPropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.mimi.localllm"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.mimi.localllm"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        ndk {
            abiFilters += listOf("arm64-v8a")
        }

        externalNativeBuild {
            cmake {
                cppFlags += "-std=c++17 -O3"
                arguments += listOf("-DANDROID_STL=c++_shared")
            }
        }
    }

    signingConfigs {
        create("mimiFixed") {
            val envStorePath = System.getenv("ANDROID_KEYSTORE_PATH")
            val storeFilePath = envStorePath ?: "signing/${signingProps.getProperty("storeFile", "mimi-dev.p12")}"
            storeFile = file(storeFilePath)
            storeType = System.getenv("ANDROID_KEYSTORE_TYPE") ?: signingProps.getProperty("storeType", "PKCS12")
            storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD") ?: signingProps.getProperty("storePassword", "")
            keyAlias = System.getenv("ANDROID_KEY_ALIAS") ?: signingProps.getProperty("keyAlias", "")
            keyPassword = System.getenv("ANDROID_KEY_PASSWORD") ?: signingProps.getProperty("keyPassword", "")
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("mimiFixed")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("mimiFixed")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.okhttp)
    implementation(libs.jsoup)
}
