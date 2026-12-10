import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.chaquo.python")
}

// BoardHack release signing: secrets live outside the repository. Gradle only
// reads the path to a properties file from BOARDHACK_SIGNING_PROPERTIES or
// from the machine-specific local.properties, never from version control.
val boardHackLocalProperties = Properties().apply {
    val localPropertiesFile = rootProject.file("local.properties")
    if (localPropertiesFile.exists()) {
        localPropertiesFile.inputStream().use { load(it) }
    }
}
val boardHackSigningPropertiesFile = System.getenv("BOARDHACK_SIGNING_PROPERTIES")
    ?.takeIf { it.isNotBlank() }
    ?.let { file(it) }
    ?: boardHackLocalProperties.getProperty("boardhackSigningProperties")
        ?.takeIf { it.isNotBlank() }
        ?.let { file(it) }
val boardHackSigningProperties = boardHackSigningPropertiesFile
    ?.takeIf { it.exists() }
    ?.let { signingFile ->
        Properties().apply { signingFile.inputStream().use { load(it) } }
    }
val hasBoardHackSigning = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    .all { !boardHackSigningProperties?.getProperty(it).isNullOrBlank() }

// Update source: the public site/repo that hosts stable releases. The owner
// is machine-configured here (local.properties / -PupdateRepo) until repos
// are created; placeholder keeps local builds working.
val updateRepoValue = providers.gradleProperty("updateRepo").orNull
    ?.takeIf { it.isNotBlank() }
    ?: System.getenv("BOARDHACK_UPDATE_REPO")?.takeIf { it.isNotBlank() }
    ?: boardHackLocalProperties.getProperty("updateRepo")?.takeIf { it.isNotBlank() }
    ?: "ForlTC/boardhack-site"
val updateApiUrlValue = providers.gradleProperty("updateApiUrl").orNull
    ?.takeIf { it.isNotBlank() }
    ?: System.getenv("BOARDHACK_UPDATE_API_URL")?.takeIf { it.isNotBlank() }
    ?: boardHackLocalProperties.getProperty("updateApiUrl")?.takeIf { it.isNotBlank() }
    ?: ""

android {
    namespace = "com.ugolki.assistant"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.ugolki.assistant"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "UPDATE_REPO", "\"$updateRepoValue\"")
        buildConfigField("String", "UPDATE_API_URL", "\"$updateApiUrlValue\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
        // Python-среда и Stockfish собираются только под arm64 (Poco M3 Pro 5G);
        // добавить x86_64, если понадобится эмулятор
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    signingConfigs {
        if (hasBoardHackSigning) {
            val signingProperties = boardHackSigningProperties!!
            create("release") {
                storeFile = file(signingProperties.getProperty("storeFile"))
                storePassword = signingProperties.getProperty("storePassword")
                keyAlias = signingProperties.getProperty("keyAlias")
                keyPassword = signingProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            if (hasBoardHackSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
            isMinifyEnabled = false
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

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.11"
    }

    packaging {
        // Stockfish запускается как отдельный процесс из nativeLibraryDir:
        // без извлечения (extractNativeLibs=false) файл на диске не
        // появляется, а exec из каталога приложения запрещён W^X.
        jniLibs {
            useLegacyPackaging = true
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Chaquopy: Python 3.11; buildPython берём из local.properties (машино-зависимый
// путь к python 3.11 с pip), numpy и loguru — runtime-зависимости ядра py-draughts
val buildPythonPath: String? = rootProject.file("local.properties")
    .takeIf { it.exists() }
    ?.readLines()
    ?.firstOrNull { it.startsWith("buildPython=") }
    ?.substringAfter("buildPython=")
    ?.trim()

chaquopy {
    defaultConfig {
        version = "3.11"
        if (buildPythonPath != null) {
            buildPython = listOf(buildPythonPath)
        }
        pip {
            install("numpy")
            install("loguru")
        }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")
    implementation("androidx.activity:activity-compose:1.8.2")

    // Compose BOM
    val composeBom = platform("androidx.compose:compose-bom:2024.04.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // ViewModel Compose & Coroutines
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.0")

    // DataStore (Preferences)
    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Шахматные правила (легальность ходов, FEN/PGN, статусы) для будущей шахматной игры;
    // поисковый движок — внешний Stockfish (Apache-2.0, https://github.com/bhlangonijr/chesslib)
    implementation("com.github.bhlangonijr:chesslib:1.3.7")

    // Testing
    testImplementation("org.json:json:20160810")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.0")

    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test:runner:1.5.2")
    androidTestImplementation(composeBom)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

/**
 * Выгружает свежий debug-APK с постоянным именем для выкладывания на сайт:
 *   ./gradlew :app:exportApk                  -> apk/ugolki-debug.apk
 *   ./gradlew :app:exportApk -PapkExportDir=/путь -> в указанный каталог
 */
tasks.register<Copy>("exportApk") {
    dependsOn("assembleDebug")
    from(layout.buildDirectory.file("outputs/apk/debug/app-debug.apk"))
    into(
        providers.gradleProperty("apkExportDir")
            .orElse(layout.projectDirectory.dir("../apk").asFile.absolutePath),
    )
    rename { "ugolki-debug.apk" }
}

/**
 * Выгружает подписанный release-APK с постоянным именем для релиза сайта:
 *   ./gradlew :app:exportReleaseApk           -> apk/app.apk
 *   ./gradlew :app:exportReleaseApk -PapkExportDir=/путь -> в указанный каталог
 * Задача отключена, пока не задан BOARDHACK_SIGNING_PROPERTIES.
 */
tasks.register<Copy>("exportReleaseApk") {
    dependsOn("assembleRelease")
    enabled = hasBoardHackSigning
    from(layout.buildDirectory.file("outputs/apk/release/app-release.apk"))
    into(
        providers.gradleProperty("apkExportDir")
            .orElse(layout.projectDirectory.dir("../apk").asFile.absolutePath),
    )
    rename { "app.apk" }
}
