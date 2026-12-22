import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Version: Semantic Versioning, read from ../version.properties (the only place to edit it).
val versionProps = Properties().apply { rootProject.file("version.properties").inputStream().use { load(it) } }
val vMajor = versionProps.getProperty("VERSION_MAJOR").trim().toInt()
val vMinor = versionProps.getProperty("VERSION_MINOR").trim().toInt()
val vPatch = versionProps.getProperty("VERSION_PATCH").trim().toInt()
require(vMajor >= 0 && vMinor in 0..99 && vPatch in 0..99) {
    "version.properties: MAJOR must be >= 0 and MINOR and PATCH must be 0..99 (got $vMajor.$vMinor.$vPatch)"
}
val appVersionName = "$vMajor.$vMinor.$vPatch"
val appVersionCode = vMajor * 10_000 + vMinor * 100 + vPatch

// The APK file name carries the version, for example cosmic-apex-0.1.0-debug.apk.
base { archivesName.set("cosmic-apex-$appVersionName") }

tasks.register("printVersion") { doLast { println(appVersionName) } }

android {
    namespace = "com.cosmicapex"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.cosmicapex"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    buildFeatures { buildConfig = true }   // BuildConfig.VERSION_NAME is shown at the bottom of the list

    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with the debug key so that the release APK can be installed directly.
            // Switch to your own key before publishing on Google Play.
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    // Android Lint with the project's decisions in lint.xml; every other warning fails the build.
    lint {
        lintConfig = file("lint.xml")
        warningsAsErrors = true
        abortOnError = true
        checkDependencies = false
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
