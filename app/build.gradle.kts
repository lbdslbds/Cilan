plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.lbdslbds.cilan"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }
    buildToolsVersion = "37.0.0"
    defaultConfig {
        applicationId = "io.github.lbdslbds.cilan"
        minSdk = 36
        targetSdk = 37
        versionCode = 3
        versionName = "1.1.1"
        testInstrumentationRunner = "io.github.lbdslbds.cilan.FlowTest"
    }
    buildTypes {
        debug { applicationIdSuffix = ".debug" }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        // The UI replays synthetic responses without running an instrumentation process.
        create("benchmark") {
            initWith(getByName("release"))
            applicationIdSuffix = ".benchmark"
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20261213")
}
