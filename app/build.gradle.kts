plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}

val assetsDir = layout.buildDirectory.dir("dictionary")
val prepareDictionary by tasks.registering(Exec::class) {
    workingDir(rootDir)
    inputs.files(rootProject.file("tools/pack.py"), rootProject.fileTree("lexicon"))
    outputs.dir(assetsDir)
    commandLine(providers.environmentVariable("PYTHON").getOrElse(
        if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3"
    ), "tools/pack.py")
}

android {
    namespace = "io.github.lbdslbds.cilan"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.lbdslbds.cilan"
        minSdk = 36
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    sourceSets.getByName("main").assets.srcDir(assetsDir)
    androidResources { noCompress += "clx" }
}

tasks.named("preBuild").configure { dependsOn(prepareDictionary) }
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
