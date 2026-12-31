import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.android)
    alias(libs.plugins.jetbrains.kotlin.ksp)
    alias(libs.plugins.compose.compiler)
    jacoco
}

// Signature de version : renseigner keystore.properties (non versionné) ou les
// variables d'environnement ORHUN_KEYSTORE, ORHUN_KEYSTORE_PASSWORD, ORHUN_KEY_ALIAS,
// ORHUN_KEY_PASSWORD. Sans clé, la version release reste non signée.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}
fun signingValue(key: String, env: String): String? =
    (keystoreProperties.getProperty(key) ?: System.getenv(env))?.takeIf { it.isNotBlank() }
val releaseStoreFile = signingValue("storeFile", "ORHUN_KEYSTORE")?.let { rootProject.file(it) }
val hasReleaseKey = releaseStoreFile?.exists() == true

android {
    namespace = "com.harputoglu.orhun"
    compileSdk = 35
    ndkVersion = "26.1.10909125"

    defaultConfig {
        applicationId = "com.harputoglu.orhun"
        minSdk = 30
        targetSdk = 35
        versionCode = 10
        versionName = "0.2.8"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        ndk {
            // llama.cpp précompilé pour les processeurs Android courants.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingValue("storePassword", "ORHUN_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "ORHUN_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "ORHUN_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Couverture des tests unitaires JVM (rapport : ./gradlew jacocoTestReport).
            enableUnitTestCoverage = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseKey) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }
    buildFeatures {
        compose = true
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            excludes += "/META-INF/DEPENDENCIES"
            excludes += "/META-INF/LICENSE*"
            excludes += "/META-INF/NOTICE*"
        }
    }
    testOptions {
        unitTests.all {
            it.extensions.configure<org.gradle.testing.jacoco.plugins.JacocoTaskExtension> {
                isIncludeNoLocationClasses = true
                excludes = listOf("jdk.internal.*")
            }
        }
    }
}

// Tâche de test des packs de langue : génère les clés utilisées, vérifie les 39 packs,
// le format, la synchronisation et les caractères suspects.
tasks.register<Exec>("testLanguagePacks") {
    group = "verification"
    description = "Génère les clés utilisées et vérifie les 39 packs de langue."
    workingDir = rootProject.projectDir
    commandLine("python3", "tools/check_language_packs.py")
}

// Tâche de contrôle des libellés TV : chaque pack doit contenir toutes les clés TV.
tasks.register<Exec>("testTvLanguageKeys") {
    group = "verification"
    description = "Vérifie que chaque pack de langue contient les libellés TV."
    workingDir = rootProject.projectDir
    commandLine("python3", "tools/check_tv_language_keys.py")
}

// Rapport de couverture : ./gradlew jacocoTestReport (HTML : app/build/reports/jacoco/jacocoTestReport/html/index.html)
tasks.register<org.gradle.testing.jacoco.tasks.JacocoReport>("jacocoTestReport") {
    dependsOn("testDebugUnitTest")
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
    val buildDir = layout.buildDirectory.get().asFile
    classDirectories.setFrom(
        fileTree("$buildDir/tmp/kotlin-classes/debug") {
            exclude(
                "**/R.class", "**/R$*.class", "**/BuildConfig.*", "**/Manifest*.*",
                "**/*ComposableSingletons*.*", "**/*_Factory*.*", "**/*_Impl*.*",
                "**/AppDatabase_Impl*.*"
            )
        }
    )
    sourceDirectories.setFrom(files("src/main/java", "src/main/kotlin"))
    executionData.setFrom(
        fileTree(buildDir) {
            include("outputs/unit_test_code_coverage/**/*.exec")
            include("jacoco/*.exec")
        }
    )
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.leanback)
    implementation(libs.coil.compose)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.vosk.android)
    implementation(libs.androidx.fragment.ktx)
    implementation(libs.androidx.biometric)
    implementation(libs.sqlcipher.android)
    implementation(libs.pdfbox.android)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    testImplementation(libs.junit)
    testImplementation("org.json:json:20231013")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
