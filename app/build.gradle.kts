import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Release signing: reads keystore.properties (git-ignored) from the project
// root when it exists; without it the release build is simply unsigned.
val keystoreProps = Properties()
rootProject.file("keystore.properties").takeIf { it.exists() }
    ?.inputStream()?.use { keystoreProps.load(it) }

android {
    namespace = "com.jellymusic.player"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.jellymusic.player"
        // Android 14 (tablets) as the minimum supported version
        minSdk = 34
        // Android 16 as the target platform
        targetSdk = 36
        versionCode = 299
        versionName = "1.32.51"

        vectorDrawables.useSupportLibrary = true
    }

    signingConfigs {
        if (keystoreProps.containsKey("storeFile")) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isMinifyEnabled = false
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
        resources.excludes.add("/META-INF/{AL2.0,LGPL2.1}")
    }
}

dependencies {
    // Core / lifecycle
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")

    // Compose (BOM keeps everything aligned - recommended by Google)
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.3.1")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.window:window:1.3.0") // adaptive layouts for tablets/foldables

    // Networking - HTTPS only, Retrofit + OkHttp + kotlinx.serialization
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    implementation("com.jakewharton.retrofit:retrofit2-kotlinx-serialization-converter:1.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.squareup.okhttp3:logging-interceptor:4.12.0")

    // Secure local storage for session tokens (Android Keystore backed)
    implementation("androidx.security:security-crypto:1.1.0-alpha06")

    // Media playback (Google's recommended modern player stack)
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    // HLS: needed to play what the server transcodes (a quality limit below a
    // track's bitrate, or a format the phone cannot decode). Without this module
    // ExoPlayer cannot play .m3u8 at all - Jellify and the Jellyfin app have it.
    implementation("androidx.media3:media3-exoplayer-hls:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.media3:media3-common:1.5.1")
    // Lets ExoPlayer stream over the same connection-pooled, HTTP/2-capable
    // OkHttp client already used for API calls, instead of Android's basic
    // HttpURLConnection-based default - meaningfully reduces per-track
    // connection setup latency when skipping between tracks.
    implementation("androidx.media3:media3-datasource-okhttp:1.5.1")

    // Chromecast support: the phone acts purely as a remote control once
    // casting, sending the same authenticated stream URL the app already
    // builds for local playback - the Chromecast device fetches it
    // directly from the Jellyfin server itself, not through the phone.
    // mediarouter is needed specifically for the standard Cast button
    // (MediaRouteButton) - Google doesn't provide a native Compose
    // equivalent, so it's wrapped via AndroidView.
    implementation("com.google.android.gms:play-services-cast-framework:22.2.0")
    implementation("androidx.mediarouter:mediarouter:1.7.0")
    // Needed so the app's own theme (see themes.xml) can resolve
    // AppCompat's `colorPrimary` attribute - MediaRouteButton (the Cast
    // button) and its device-picker dialog both read this to compute
    // contrast, and it's a different attribute from the platform's
    // android:colorPrimary.
    // Needed specifically for MainActivity to be a FragmentActivity -
    // MediaRouteButton (the Cast button) requires this to show its
    // device-picker dialog. Deliberately FragmentActivity, not
    // AppCompatActivity: the latter would also require the app's theme to
    // be AppCompat-based, which it isn't (built entirely with Compose) -
    // FragmentActivity satisfies Cast's requirement without that.
    implementation("androidx.fragment:fragment-ktx:1.8.5")

    implementation("androidx.appcompat:appcompat:1.7.0")

    // Image loading
    implementation("io.coil-kt:coil-compose:2.7.0")


    // Async
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
