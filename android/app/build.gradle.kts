import java.net.URI
import java.security.MessageDigest
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val gitShaProvider = providers.exec {
    commandLine("git", "rev-parse", "--short", "HEAD")
    isIgnoreExitValue = true
}.standardOutput.asText.map { raw ->
    val cleaned = raw.trim()
    if (cleaned.matches(Regex("[0-9a-fA-F]{4,12}"))) cleaned else "unknown"
}.orElse("unknown")

abstract class DownloadSherpaOnnxAarTask : DefaultTask() {
    @get:Input
    abstract val aarUrl: Property<String>

    @get:Input
    abstract val expectedSha256: Property<String>

    @get:OutputFile
    abstract val outputFile: RegularFileProperty

    @TaskAction
    fun downloadIfNeeded() {
        val target = outputFile.get().asFile
        val expected = expectedSha256.get().lowercase()

        if (target.exists() && sha256Hex(target) == expected) {
            logger.lifecycle("sherpa-onnx AAR already verified: ${target.name}")
            return
        }

        target.parentFile.mkdirs()
        val tempFile = target.resolveSibling("${target.name}.part")
        logger.lifecycle("Downloading ${aarUrl.get()} ...")
        URI(aarUrl.get()).toURL().openStream().use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }

        val actual = sha256Hex(tempFile)
        if (actual != expected) {
            tempFile.delete()
            throw GradleException(
                "SHA-256 mismatch for ${target.name}: expected $expected, got $actual"
            )
        }

        if (target.exists()) {
            target.delete()
        }
        if (!tempFile.renameTo(target)) {
            tempFile.copyTo(target, overwrite = true)
            tempFile.delete()
        }
        logger.lifecycle("Verified sherpa-onnx AAR SHA-256: $actual")
    }

    private fun sha256Hex(file: java.io.File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { stream ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                digest.update(buf, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}

val sherpaOnnxAarFile = layout.projectDirectory.file("libs/sherpa-onnx-2.0.3.aar")
val downloadSherpaOnnxAar = tasks.register<DownloadSherpaOnnxAarTask>("downloadSherpaOnnxAar") {
    aarUrl.set("https://github.com/k2-fsa/sherpa-onnx/releases/download/v2.0.3/sherpa-onnx-2.0.3.aar")
    expectedSha256.set("4c766e2e74c9d33d595338c21fe3b305c73ba45d47e96a235675c33142a2ec50")
    outputFile.set(sherpaOnnxAarFile)
}

android {
    namespace = "org.hermestalk.aac"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "org.hermestalk.aac"
        minSdk = 26
        targetSdk = 36
        versionCode = 47
        versionName = "1.10.0"

        buildConfigField("String", "GIT_SHA", "\"${gitShaProvider.get()}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePropsFile = rootProject.file("keystore.properties")
    val keystoreProps = Properties().apply {
        if (keystorePropsFile.isFile) {
            keystorePropsFile.inputStream().use { load(it) }
        }
    }
    val hasReleaseKeystore = keystorePropsFile.isFile &&
        !keystoreProps.getProperty("storeFile").isNullOrBlank() &&
        !keystoreProps.getProperty("storePassword").isNullOrBlank() &&
        !keystoreProps.getProperty("keyAlias").isNullOrBlank() &&
        !keystoreProps.getProperty("keyPassword").isNullOrBlank()

    signingConfigs {
        if (hasReleaseKeystore) {
            create("release") {
                val rawStorePath = keystoreProps.getProperty("storeFile").trim()
                val resolvedStore = file(rawStorePath).let { candidate ->
                    if (candidate.isAbsolute) candidate else rootProject.file(rawStorePath)
                }
                storeFile = resolvedStore
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    val isBundleTaskRequested = gradle.startParameter.taskNames.any { taskName ->
        taskName.contains("bundle", ignoreCase = true)
    }

    splits {
        abi {
            // AGP forbids ABI splits during :bundleRelease; disable automatically for AAB tasks
            // while keeping per-ABI split APKs active for :assembleDebug / :assembleRelease.
            isEnable = !isBundleTaskRequested
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = false
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            ndk {
                // Upstream third-party AARs (androidx.graphics.path, onnxruntime, sherpa-onnx) ship
                // pre-stripped .so binaries, so Play Console's native debug symbols advisory is expected
                // and non-blocking while SYMBOL_TABLE captures symbols for any unstripped native objects.
                debugSymbolLevel = "SYMBOL_TABLE"
            }
            signingConfig = if (hasReleaseKeystore) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        jniLibs {
            useLegacyPackaging = false
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn(downloadSherpaOnnxAar)
}

dependencies {
    implementation(files("libs/sherpa-onnx-2.0.3.aar") {
        builtBy(downloadSherpaOnnxAar)
    })

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.caverock.androidsvg)
    implementation(libs.play.app.update.ktx)
    implementation(libs.play.services.auth)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.xerial:sqlite-jdbc:3.47.2.0")

    debugImplementation(libs.androidx.compose.ui.tooling)
}
