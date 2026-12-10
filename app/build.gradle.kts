plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kapt)
}

// Version name lives in gradle.properties; the version code is derived from it with the same
// formula the self-updater uses (major*1_000_000 + minor*1_000 + patch), so "is a newer release
// available?" compares like with like.
val orbVersionName: String = providers.gradleProperty("orb.version.name").get()
val orbVersionCode: Int = orbVersionName.removePrefix("v").split('.').map { it.toInt() }.let {
    it.getOrElse(0) { 0 } * 1_000_000 + it.getOrElse(1) { 0 } * 1_000 + it.getOrElse(2) { 0 }
}

// Signing: CI and releases MUST use one fixed keystore, otherwise Android rejects updates
// ("package conflicts with an existing package"). Supply it through environment variables.
val orbKeystorePath: String? = System.getenv("ORB_KEYSTORE_PATH")

android {
    namespace = "com.orb.assistant"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.orb.assistant"
        minSdk = 27
        targetSdk = 34
        versionCode = orbVersionCode
        versionName = orbVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (orbKeystorePath != null && file(orbKeystorePath).exists()) {
            create("orb") {
                storeFile = file(orbKeystorePath)
                storePassword = System.getenv("ORB_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ORB_KEY_ALIAS")
                keyPassword = System.getenv("ORB_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("orb")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isMinifyEnabled = false
            isShrinkResources = false
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.findByName("orb") ?: signingConfigs.getByName("debug")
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
    implementation(project(":core"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.window)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.security.crypto)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.runtime)
    implementation(libs.compose.animation)

    implementation(libs.hilt.android)
    kapt(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)
    implementation(libs.gson)

    implementation(libs.accompanist.permissions)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)

    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.tooling.preview)
}
