import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

/**
 * One entry per app in the series. Adding an app = adding a line here.
 *  - platforms: comma-separated Platform ids the app accepts ("" = every platform)
 *  - ffmpeg: bundle ffmpeg (+35 MB/ABI). Only needed where audio and video are served
 *    as separate streams (Reddit, YouTube, ...). Single-platform apps skip it.
 */
data class Brand(
    val id: String,
    val label: String,
    val platforms: String,
    val seed: String,
    val ffmpeg: Boolean,
)

val brands = listOf(
    Brand("universal", "SaveKit", "", "#5B6CFF", ffmpeg = true),
    Brand("tiktok", "SaveKit TT", "tiktok,douyin", "#F0406B", ffmpeg = false),
    Brand("instagram", "SaveKit IG", "instagram", "#C2409A", ffmpeg = false),
    Brand("facebook", "SaveKit FB", "facebook", "#2D7FF9", ffmpeg = false),
    Brand("twitter", "SaveKit X", "x", "#7C8BA1", ffmpeg = false),
)

// Real AdMob ids go in ads.properties (see ads.properties.example). Without it, Google's
// public test ids are used, which is also what every debug build uses.
val adsProps = Properties().apply {
    val f = rootProject.file("ads.properties")
    if (f.exists()) f.inputStream().use(::load)
}
fun adId(brand: String, key: String, test: String): String =
    adsProps.getProperty("$brand.$key") ?: test

val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use(::load)
}

android {
    namespace = "dev.realitech.downloader"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "dev.realitech.downloader"
        // 26 = first release with adaptive icons and notification channels; below it is ~1% of devices.
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField(
            "boolean", "ALLOW_YOUTUBE",
            (providers.gradleProperty("allowYoutube").orNull == "true").toString(),
        )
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
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    flavorDimensions += "brand"
    productFlavors {
        brands.forEach { b ->
            create(b.id) {
                dimension = "brand"
                applicationIdSuffix = ".${b.id}"
                resValue("string", "app_name", b.label)
                resValue("color", "brand_seed", b.seed)
                buildConfigField("String", "BRAND_PLATFORMS", "\"${b.platforms}\"")
                buildConfigField("boolean", "HAS_FFMPEG", b.ffmpeg.toString())
                buildConfigField("String", "ADMOB_BANNER", "\"${adId(b.id, "banner", "ca-app-pub-3940256099942544/9214589741")}\"")
                buildConfigField("String", "ADMOB_NATIVE", "\"${adId(b.id, "native", "ca-app-pub-3940256099942544/2247696110")}\"")
                buildConfigField("String", "ADMOB_INTERSTITIAL", "\"${adId(b.id, "interstitial", "ca-app-pub-3940256099942544/1033173712")}\"")
                manifestPlaceholders["admobAppId"] = adId(b.id, "appId", "ca-app-pub-3940256099942544~3347511713")
            }
        }
    }

    // The extractor ships native binaries; one APK per ABI keeps downloads small.
    // App Bundles split by ABI on their own, and the build fails if both are requested,
    // so per-ABI APKs are switched off whenever a bundle task is being run.
    val buildingBundle = gradle.startParameter.taskNames.any { it.contains("bundle", ignoreCase = true) }
    splits {
        abi {
            isEnable = !buildingBundle
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86_64")
            isUniversalApk = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    packaging {
        // The extractor executes its bundled python from nativeLibraryDir, so the
        // .so files must be extracted to disk at install time.
        jniLibs.useLegacyPackaging = true
        resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/*.kotlin_module")
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    debugImplementation(libs.compose.ui.tooling)

    implementation(libs.coroutines.android)
    implementation(libs.coil.compose)
    implementation(libs.coil.video)
    implementation(libs.coil.network)

    implementation(libs.ytdl.library)
    brands.filter { it.ffmpeg }.forEach { add("${it.id}Implementation", libs.ytdl.ffmpeg) }

    implementation(libs.play.ads)
    implementation(libs.ump)
    implementation(libs.billing)
}
