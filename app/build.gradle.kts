plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.pungcha.pitchspeed"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.pungcha.pitchspeed"
        minSdk = 26
        targetSdk = 34
        // GitHub에서 자동으로 빌드할 때는 번호가 저절로 올라간다
        versionCode = (System.getenv("VERSION_CODE") ?: "1").toInt()
        versionName = System.getenv("VERSION_NAME") ?: "1.0"
    }

    // 항상 같은 키로 서명 → 새 APK를 덮어 설치하면 그대로 업데이트됨
    signingConfigs {
        create("family") {
            storeFile = file("pitchspeed.jks")
            storePassword = "pitch1234"
            keyAlias = "pitchspeed"
            keyPassword = "pitch1234"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("family")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("family")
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
    // 앱 안의 측정기 화면을 https 주소처럼 열어 주는 도구 (카메라가 켜지려면 필요)
    implementation("androidx.webkit:webkit:1.11.0")
    // 업데이트 파일을 설치 화면에 넘겨줄 때 필요
    implementation("androidx.core:core-ktx:1.13.1")
}
