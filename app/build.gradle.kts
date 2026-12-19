plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.cover.launcher"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.cover.launcher"
        minSdk = 31
        targetSdk = 35
        // Mỗi lần build trên GitHub Actions số này tăng lên, nên cài đè được lên bản cũ.
        val run = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull() ?: 1
        versionCode = run
        versionName = "1.$run"
    }

    // Khóa ký cố định, nằm trong repo. Bản build nào cũng ký bằng khóa này nên Android
    // coi là cùng một app và cho cài đè (khóa debug tự sinh của GitHub Actions thì mỗi lần một khác).
    signingConfigs {
        create("shared") {
            storeFile = file("foldless.keystore")
            storePassword = "foldless123"
            keyAlias = "foldless"
            keyPassword = "foldless123"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("shared")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
