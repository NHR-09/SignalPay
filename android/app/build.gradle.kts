import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val ndkRelease = "28.2.13676358"
val rustProject = rootProject.file("../core")
val inputsForRust = fileTree(rustProject) {
    include("Cargo.toml", "Cargo.lock", "src/**")
}
val nativeDir = layout.buildDirectory.dir("generated/rustJni")
val platforms = mapOf(
    "arm64-v8a" to ("aarch64-linux-android" to "aarch64-linux-android24"),
    "armeabi-v7a" to ("armv7-linux-androideabi" to "armv7a-linux-androideabi24"),
    "x86_64" to ("x86_64-linux-android" to "x86_64-linux-android24"),
)
val windows = System.getProperty("os.name").startsWith("Windows")
val host = when {
    windows -> "windows-x86_64"
    System.getProperty("os.name").startsWith("Mac") -> "darwin-x86_64"
    else -> "linux-x86_64"
}
val local = Properties().apply {
    val path = rootProject.file("local.properties")
    if (path.exists()) path.inputStream().use { load(it) }
}
val sdk = local.getProperty("sdk.dir") ?: System.getenv("ANDROID_HOME")
val clang = file("$sdk/ndk/$ndkRelease/toolchains/llvm/prebuilt/$host/bin/" +
    if (windows) "clang.exe" else "clang")

val rustTasks = platforms.map { (abi, pair) ->
    val (target, androidTarget) = pair
    val prefix = "CARGO_TARGET_" + target.uppercase().replace('-', '_')
    val outDir = nativeDir.map { it.dir(abi) }
    tasks.register<Exec>("buildRust_" + abi.replace('-', '_')) {
        inputs.files(inputsForRust)
        inputs.property("ndk", ndkRelease)
        outputs.file(outDir.map { it.file("libsignalpay.so") })
        workingDir(rustProject)
        environment("${prefix}_LINKER", clang.absolutePath)
        environment("${prefix}_RUSTFLAGS",
            "-C link-arg=--target=$androidTarget -C link-arg=-Wl,-z,max-page-size=16384")
        commandLine("cargo", "build", "--release", "--locked", "--target", target)
        doLast {
            copy {
                from(rustProject.resolve("target/$target/release/libsignalpay.so"))
                into(outDir)
            }
        }
    }
}
val hostRust = tasks.register<Exec>("buildHostRust") {
    inputs.files(inputsForRust)
    outputs.file(rustProject.resolve("target/debug/" + System.mapLibraryName("signalpay")))
    workingDir(rustProject)
    commandLine("cargo", "build", "--locked")
}

android {
    namespace = "in.offlineguide.signalpay"
    compileSdk = 36
    ndkVersion = ndkRelease
    defaultConfig {
        applicationId = "in.offlineguide.signalpay"
        minSdk = 24
        targetSdk = 36
        versionCode = 8
        versionName = "0.8.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    sourceSets["main"].apply {
        jniLibs.srcDir(nativeDir)
        assets.srcDir(rootProject.file("../assets"))
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    testOptions.unitTests.isIncludeAndroidResources = true
}

tasks.named("preBuild") { dependsOn(rustTasks) }
tasks.withType<Test>().configureEach {
    // The host JNI library cannot be loaded twice in different Robolectric class loaders.
    forkEvery = 1
    dependsOn(hostRust)
    systemProperty("java.library.path", rustProject.resolve("target/debug").absolutePath)
    systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
    maxHeapSize = "1200m"
}

dependencies {
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
}
