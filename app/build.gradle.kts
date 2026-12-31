import java.util.Properties
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Release signing key, not in git; see "Releasing" in README.md.
val keystoreFile = rootProject.file("keystore.properties")
val keystore = Properties().apply {
    if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) }
}

android {
    namespace = "dev.jewel.voicetotext"
    compileSdk {
        version = release(37)
    }
    ndkVersion = "28.2.13676358"

    defaultConfig {
        applicationId = "dev.jewel.voicetotext"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        // The ABIs cargoBuild makes the speech library for.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreFile.exists()) {
            create("release") {
                fun setting(name: String) =
                    keystore.getProperty(name) ?: throw GradleException("keystore.properties has no $name")
                storeFile = rootProject.file(setting("storeFile"))
                storePassword = setting("storePassword")
                keyAlias = setting("keyAlias")
                keyPassword = setting("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // Without a release key, sign with the debug key so that the APK can still be installed.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

/** Builds native/ (the JNI bridge and tinyasr) with cargo, one library per ABI. */
abstract class CargoBuildTask @Inject constructor(private val execOps: ExecOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal
    abstract val crateDir: DirectoryProperty

    @get:Internal
    abstract val ndkDir: DirectoryProperty

    @get:Input
    abstract val ndkVersion: Property<String>

    @get:Input
    abstract val minSdk: Property<Int>

    /** ABI to Rust target. */
    @get:Input
    abstract val targets: MapProperty<String, String>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun build() {
        // Android Studio does not see the shell's PATH, so prefer rustup's own location.
        val cargo = File(System.getProperty("user.home"), ".cargo/bin/cargo").takeIf { it.canExecute() }?.path ?: "cargo"
        val toolchain = ndkDir.get().asFile.resolve("toolchains/llvm/prebuilt").listFiles()!!.first { it.isDirectory }
        val crate = crateDir.get().asFile
        execOps.exec {
            workingDir = crate
            targets.get().values.forEach { target ->
                val clang = if (target.startsWith("armv7")) target.replaceFirst("armv7", "armv7a") else target
                val variable = "CARGO_TARGET_${target.uppercase().replace('-', '_')}"
                environment("${variable}_LINKER", toolchain.resolve("bin/$clang${minSdk.get()}-clang").path)
                // tinyasr's 32-bit ARM code is written for NEON, which Rust leaves off by default.
                if (target.startsWith("armv7")) environment("${variable}_RUSTFLAGS", "-C target-feature=+neon")
            }
            commandLine(listOf(cargo, "build", "--release", "--locked", "--lib") + targets.get().values.flatMap { listOf("--target", it) })
        }
        targets.get().forEach { (abi, target) ->
            crate.resolve("target/$target/release/libvoicetotext.so")
                .copyTo(outputDir.get().asFile.resolve("$abi/libvoicetotext.so"), overwrite = true)
        }
    }
}

val cargoBuild = tasks.register<CargoBuildTask>("cargoBuild") {
    val native = rootProject.layout.projectDirectory.dir("native")
    crateDir = native
    sources.from(native.asFileTree.matching { include("**/*.rs", "**/Cargo.toml", "Cargo.lock"); exclude("target/**") })
    ndkDir = androidComponents.sdkComponents.ndkDirectory
    ndkVersion = android.ndkVersion
    minSdk = android.defaultConfig.minSdk
    targets = mapOf(
        "arm64-v8a" to "aarch64-linux-android",
        "armeabi-v7a" to "armv7-linux-androideabi",
        "x86_64" to "x86_64-linux-android",
    )
}

androidComponents {
    onVariants { variant ->
        variant.sources.jniLibs?.addGeneratedSourceDirectory(cargoBuild, CargoBuildTask::outputDir)
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}