import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing: keystore.properties (not in git) has storeFile, storePassword, keyAlias, keyPassword.
val signing = Properties().apply {
    rootProject.file("keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    namespace = "id.my.sandymind.skinplayer"
    compileSdk = 36

    defaultConfig {
        applicationId = "id.my.sandymind.skinplayer"
        minSdk = 29
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    // full: everything, shared as an APK. play: for Google Play, without the "download with
    // MediaTools" buttons (Play doesn't allow helping to download from YouTube) and without the
    // donation links (Play has its own rules for payments).
    flavorDimensions += "store"
    productFlavors {
        create("full") { dimension = "store"; buildConfigField("boolean", "DOWNLOADS", "true"); buildConfigField("boolean", "DONATIONS", "true") }
        create("play") { dimension = "store"; buildConfigField("boolean", "DOWNLOADS", "false"); buildConfigField("boolean", "DONATIONS", "false") }
    }

    if (!signing.isEmpty) signingConfigs.create("release") {
        storeFile = file(signing.getProperty("storeFile"))
        storePassword = signing.getProperty("storePassword")
        keyAlias = signing.getProperty("keyAlias")
        keyPassword = signing.getProperty("keyPassword")
    }

    buildTypes {
        release {
            if (!signing.isEmpty) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Like release (shrunk, not debuggable, so as smooth), but signed with the local debug key
        // to try on a phone. Not for publishing.
        create("profile") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
    }

    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    val media3 = "1.8.0"
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-session:$media3")
    // Google Cast: Chromecast and TVs with Cast built in.
    implementation("androidx.media3:media3-cast:$media3")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    // The Cast library brings an old Fragment; ActivityResult needs 1.3+.
    implementation("androidx.fragment:fragment:1.8.5")

    implementation(platform("androidx.compose:compose-bom:2025.11.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended") // Apache 2.0; R8 keeps only the icons used
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.core:core-ktx:1.17.0")
    // Reading and writing song tags (ID3, MP4, FLAC, Ogg); LGPL-2.1.
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.10.2")

    // QR scanner for pairing with the PC; Google's own screen, so no camera permission.
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303") // the real one; Android's is a stub in unit tests
}
