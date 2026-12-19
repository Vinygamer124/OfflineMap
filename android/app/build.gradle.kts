import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    alias(libs.plugins.compose.compiler)
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.fromTarget("21")
    }
}

// ---- Fixed signing --------------------------------------------------------------------------
// CI decodes the GitHub secret OM_KEYSTORE_BASE64 into a file and exports:
//   OM_KEYSTORE_FILE, OM_KEYSTORE_PASSWORD, OM_KEY_ALIAS, OM_KEY_PASSWORD
// Without secrets the committed fallback keystore is used, so the signature is still the same
// on every build (updates install over each other).
fun env(name: String): String? = System.getenv(name)?.takeIf { it.isNotBlank() }
val secretKeystore = env("OM_KEYSTORE_FILE")?.let { File(it) }?.takeIf { it.exists() }

val runNumber = env("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1

android {
    namespace = "app.offlinemap"
    compileSdk = providers.gradleProperty("propCompileSdkVersion").get().toInt()
    ndkVersion = "28.2.13676358"

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        applicationId = "app.offlinemap"
        minSdk = providers.gradleProperty("propMinSdkVersion").get().toInt()
        targetSdk = providers.gradleProperty("propTargetSdkVersion").get().toInt()
        versionCode = runNumber
        versionName = "1.0.$runNumber"
        base.archivesName = "OfflineMap-$versionName"
    }

    signingConfigs {
        create("fixed") {
            if (secretKeystore != null) {
                storeFile = secretKeystore
                storePassword = env("OM_KEYSTORE_PASSWORD")
                keyAlias = env("OM_KEY_ALIAS")
                keyPassword = env("OM_KEY_PASSWORD")
            } else {
                storeFile = file("offlinemap-fallback.keystore")
                storePassword = "offlinemap"
                keyAlias = "offlinemap"
                keyPassword = "offlinemap"
            }
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs["fixed"]
        }
        release {
            signingConfig = signingConfigs["fixed"]
            isMinifyEnabled = false // tạm tắt R8 để loại trừ nguyên nhân crash do rút gọn (JNI)
            isShrinkResources = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    androidResources {
        // Same extensions as the core expects uncompressed.
        noCompress += listOf("txt", "bin", "html", "png", "json", "mwm", "ttf", "sdf", "ui", "config", "csv", "spv", "obj")
        localeFilters += listOf("en", "vi")
    }

    packaging {
        jniLibs.useLegacyPackaging = false
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(project(":sdk"))
    coreLibraryDesugaring(libs.android.tools.desugar)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.text)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.activity)
    implementation("androidx.compose.material:material-icons-extended")

    implementation(libs.androidx.core)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.annotation)
    implementation(libs.androidx.preference)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.android.material) // only for the XML base theme
}

// ---- Workaround: the core's configure script ("Generating Serbian Latin strings") writes an empty
// res/values-b+sr+Latn/strings.xml when values-sr is missing (we replace the upstream app module).
// An empty XML file breaks resource merging ("Premature end of file"), so drop empty XML files first.
afterEvaluate {
    tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Resources") }.configureEach {
        doFirst {
            fileTree("src/main/res") { include("**/*.xml") }
                .filter { it.length() == 0L }
                .forEach { println("Removing empty resource file: $it"); it.delete() }
        }
    }
}
