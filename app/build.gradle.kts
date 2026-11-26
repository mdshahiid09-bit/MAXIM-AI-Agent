import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.maxim.jarvis"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.maxim.jarvis"
        minSdk = 28
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/INDEX.LIST"
            excludes += "/META-INF/io.netty.versions.properties"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // Domain & Data layers
    implementation(project(":domain"))
    implementation(project(":data"))

    // Core modules
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":core:security"))
    implementation(project(":core:permissions"))
    implementation(project(":core:navigation"))
    implementation(project(":core:notifications"))
    implementation(project(":core:downloads"))
    implementation(project(":core:updates"))
    implementation(project(":core:voice"))
    implementation(project(":core:memory"))
    implementation(project(":core:agent"))
    implementation(project(":core:automation"))
    implementation(project(":core:integrations"))

    // Feature modules
    implementation(project(":feature:onboarding"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:chat"))
    implementation(project(":feature:personas"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:providers"))
    implementation(project(":feature:voiceassistant"))
    implementation(project(":feature:devicecontrol"))
    implementation(project(":feature:terminal"))
    implementation(project(":feature:coding"))
    implementation(project(":feature:research"))
    implementation(project(":feature:files"))
    implementation(project(":feature:downloads"))
    implementation(project(":feature:updatecenter"))
    implementation(project(":feature:memory"))
    implementation(project(":feature:activity"))
    implementation(project(":feature:privacy"))

    // AndroidX & Material
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.activity.compose)
    implementation(libs.google.material)

    // Compose
    implementation(platform(libs.compose.bom))
    implementation(libs.bundles.compose.ui)

    // Navigation & Lifecycle
    implementation(libs.navigation.compose)
    implementation(libs.bundles.lifecycle.compose)

    // Hilt DI & WorkManager
    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.work)
    implementation(libs.work.runtime.ktx)
    ksp(libs.hilt.compiler)
    ksp(libs.hilt.androidx.compiler)

    // Persistence & Networking
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    implementation(libs.datastore.preferences)
    implementation(libs.bundles.network.retrofit)
    implementation(libs.bundles.network.ktor)

    // Media, Markdown & UI Helpers
    implementation(libs.coil.core)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.okhttp)
    implementation(libs.bundles.markdown)
    implementation(libs.accompanist.permissions)
    implementation(libs.accompanist.systemuicontroller)

    // Security
    implementation(libs.androidx.security.crypto)
    implementation(libs.androidx.biometric)

    // KotlinX & Logging
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.datetime)
    implementation(libs.timber)

    // Debug Tooling
    debugImplementation(libs.compose.ui.tooling.core)
    debugImplementation(libs.compose.ui.test.manifest)

    // Unit & Instrumented Testing
    testImplementation(libs.bundles.unit.testing)
    testImplementation(libs.work.testing)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.bundles.compose.testing)
    androidTestImplementation(libs.mockk.android)
    androidTestImplementation(libs.work.testing)
}
