plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.tachionx.orma"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.tachionx.orma"
        minSdk = 26
        targetSdk = 35
        buildConfigField("boolean", "PROBE", "false")
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
        versionName = "1.1.$versionCode"
    }
    signingConfigs {
        create("orma") {
            storeFile = rootProject.file("signing/orma.p12")
            storePassword = System.getenv("ORMA_PASSWORD")?.trim()
            keyAlias = "orma"; keyPassword = storePassword; storeType = "pkcs12"
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true; isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // without the secret (forks, first tests) the build still works, signed for testing only
            signingConfig = signingConfigs.getByName(if (System.getenv("ORMA_PASSWORD").isNullOrBlank()) "debug" else "orma")
        }
    }
    // the release code, shrunk the same way, with a door for the automatic checks
    buildTypes { create("check") { initWith(getByName("release")); buildConfigField("boolean", "PROBE", "true"); signingConfig = signingConfigs.getByName("debug"); matchingFallbacks += "release" } }
    splits { abi { isEnable = true; reset(); include("arm64-v8a", "x86_64"); isUniversalApk = false } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    lint { checkReleaseBuilds = false; abortOnError = false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    implementation("com.google.android.gms:play-services-fitness:21.2.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mlkit:image-labeling:17.0.9")
    testImplementation("junit:junit:4.13.2")
}
