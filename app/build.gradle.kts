plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

android {
    namespace = "rw.mworozi.mobile"
    compileSdk = 35

    defaultConfig {
        applicationId = "rw.mworozi.mobile"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"

        // One backend: the live mworozi.rw API, the same one the web app uses. Only to try a backend on this PC,
        // build with -PapiBaseUrl=http://10.0.2.2:4001/api/v1/ (emulator) or http://<PC-LAN-IP>:4001/api/v1/ (phone).
        buildConfigField("String", "API_BASE_URL", "\"${providers.gradleProperty("apiBaseUrl").getOrElse("https://mworozi.rw/api/v1/")}\"")
        // The help desk, shown on every registration step. Set with -PhelpPhone=... and -PhelpEmail=...; empty hides the box.
        buildConfigField("String", "HELP_PHONE", "\"${providers.gradleProperty("helpPhone").getOrElse("")}\"")
        buildConfigField("String", "HELP_EMAIL", "\"${providers.gradleProperty("helpEmail").getOrElse("")}\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            buildConfigField("String", "API_BASE_URL", "\"https://mworozi.rw/api/v1/\"")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

// Keep Java, Kotlin and KSP on the same JDK. Otherwise Gradle fails with "Inconsistent JVM-target compatibility".
kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)

    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)

    // OpenStreetMap tiles for pinning a farm on the map (no API key needed).
    implementation("org.osmdroid:osmdroid-android:6.1.18")

    implementation(libs.retrofit)
    implementation(libs.okhttp)
    implementation(libs.retrofit.kotlinx.converter)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.play.services.location)

    testImplementation("junit:junit:4.13.2")
}
