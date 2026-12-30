import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

// -Pabi=x86_64 (or a comma list) builds a subset for fast iteration; a release
// has all three. 32-bit x86 has no devices.
val allAbis = listOf("arm64-v8a", "armeabi-v7a", "x86_64")
val abis: List<String> = (project.findProperty("abi") as String?)
    ?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.takeIf { it.isNotEmpty() } ?: allAbis

val coreInfo = file("src/main/cpp-generated/a7800/.source-info")
fun coreField(name: String): String =
    if (!coreInfo.isFile) "unknown"
    else coreInfo.readLines().firstOrNull { it.startsWith("$name=") }?.substringAfter('=') ?: "unknown"

fun pin(script: String, name: String): String =
    Regex("""^$name="([^"]+)"""", RegexOption.MULTILINE)
        .find(rootProject.file(script).readText())!!.groupValues[1]

// libmame_fngo.so for each ABI: MAME's 7800. The first build of it takes about ten
// minutes, so it runs only when its script, its patches or its outputs change.
val buildMame by tasks.registering(Exec::class) {
    group = "build setup"
    description = "Builds MAME's Atari 7800 for every ABI."
    workingDir = rootProject.projectDir
    commandLine("bash", rootProject.file("tools/mame/build-mame.sh").absolutePath, "--all-abis")
    inputs.files(rootProject.file("tools/mame/build-mame.sh"), rootProject.fileTree("tools/mame/patches"))
    outputs.dir(project.file("src/main/mameLibs"))
}

// The session layer, from the desktop repo's pinned commit.
val stageCore by tasks.registering(Exec::class) {
    dependsOn(buildMame)                                  // for its header
    group = "build setup"
    description = "Stages the desktop's session layer at its pinned commit."
    workingDir = rootProject.projectDir
    commandLine("bash", rootProject.file("tools/core/stage-core.sh").absolutePath)
}

// libfujinet.so for each ABI and its files. The firmware build takes minutes,
// so it runs only when its script, its support files or its outputs change.
val buildFujiNet by tasks.registering(Exec::class) {
    group = "build setup"
    description = "Builds the FujiNet runtime for every ABI."
    workingDir = rootProject.projectDir
    commandLine("bash", rootProject.file("tools/fujinet/build-fujinet.sh").absolutePath, "--all-abis")
    inputs.files(
        rootProject.file("tools/fujinet/build-fujinet.sh"),
        rootProject.fileTree("tools/fujinet/support"),
        rootProject.fileTree("tools/fujinet/patches"),
    )
    outputs.dir(project.file("src/main/assets-generated/fujinet"))
    outputs.dir(project.file("src/main/jniLibs-generated"))
}

tasks.named("preBuild") { dependsOn(stageCore, buildFujiNet) }

android {
    namespace = "online.fujinet.go.atari7800"
    compileSdk = 36
    ndkVersion = pin("tools/fujinet/build-fujinet.sh", "NDK_VERSION")

    signingConfigs {
        if (keystoreProperties.isNotEmpty()) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    defaultConfig {
        applicationId = "online.fujinet.go.atari7800"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        buildConfigField("String", "CORE_VERSION", "\"${coreField("desktop_version")}\"")
        buildConfigField(
            "String", "FUJINET_COMMIT",
            "\"${pin("tools/fujinet/build-fujinet.sh", "FUJINET_COMMIT").take(9)}\"",
        )
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += abis }
        externalNativeBuild {
            // Oboe's prefab package wants the shared C++ library.
            cmake { arguments += "-DANDROID_STL=c++_shared" }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release")
            ndk { debugSymbolLevel = "FULL" }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        buildConfig = true
        compose = true
        prefab = true
    }
    sourceSets {
        getByName("main") {
            assets.srcDir("src/main/assets-generated")
            jniLibs.srcDirs("src/main/jniLibs-generated", "src/main/mameLibs")
        }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    packaging { jniLibs { useLegacyPackaging = false } }
    lint { abortOnError = true }
}

dependencies {
    implementation(libs.oboe)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons)
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.test.manifest)
}
