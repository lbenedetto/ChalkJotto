plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services)
    alias(libs.plugins.firebase.crashlytics)
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlin.compose)
}

android {
    signingConfigs {
        create("release") {
            //Define these in USER_HOME/.gradle/gradle.properties
            keyAlias = providers.gradleProperty("JOTTO_RELEASE_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("JOTTO_RELEASE_KEY_PASSWORD").get()
            storeFile = file(providers.gradleProperty("JOTTO_RELEASE_STORE_FILE").get())
            storePassword = providers.gradleProperty("JOTTO_RELEASE_STORE_PASSWORD").get()
        }
        getByName("debug") {
            storeFile = file(providers.gradleProperty("JOTTO_DEBUG_STORE_FILE").get())
        }
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
        compose = true
    }

    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    defaultConfig {
        applicationId = "com.benedetto.chalkjotto"
        minSdk = 24
        targetSdk = 37
        versionCode = 17
        versionName = "26.12.0"
        signingConfig = signingConfigs.getByName("release")
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    namespace = "com.benedetto.chalkjotto"
    lint {
        disable += "ClickableViewAccessibility"
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.coordinatorlayout)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.crashlytics)
    implementation(libs.firebase.firestore)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.recyclerview)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.vico.views)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.fragment)

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.activity.compose)
    implementation(libs.material)
}
