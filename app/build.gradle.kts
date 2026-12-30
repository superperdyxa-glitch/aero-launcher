plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.aerolaunch"
    compileSdk = 34

    // Нативный мост (игровое окно): фиксируем NDK для воспроизводимой сборки.
    ndkVersion = "26.1.10909125"

    defaultConfig {
        applicationId = "com.aerolaunch"
        minSdk = 26

        // ВАЖНО: targetSdk оставлен на 28 намеренно.
        // Начиная с Android 10 (API 29) система запрещает exec() файлов из директорий,
        // доступных приложению на запись (W^X). Лаунчер запускает java как дочерний
        // процесс из filesDir/jre, поэтому целевой SDK должен быть ниже 29 —
        // ровно так же поступают Termux и подобные проекты.
        // Если вам критичен более новый targetSdk, см. раздел «Проблемы и решения» в README.
        targetSdk = 28

        versionCode = 1
        versionName = "0.1.0"

        // Нативный мост (игровое окно): рантайм игры — arm64.
        ndk {
            abiFilters += listOf("arm64-v8a")
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        release {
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
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8"
    }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.02.00"))

    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.7.0")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    // Распаковка JRE-архивов (tar.xz / tar.gz / zip)
    implementation("org.apache.commons:commons-compress:1.26.2")
    implementation("org.tukaani:xz:1.9")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
