plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.amri.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.amri.app"
        minSdk = 29 // Android 10
        targetSdk = 35
        versionCode = 5
        versionName = "5.0"
        buildConfigField(
            "String",
            "REPO",
            "\"${System.getenv("GITHUB_REPOSITORY") ?: "OWNER/Amri"}\""
        )
        // الاحتفاظ باللغتين العربية والإنجليزية فقط لتقليل الحجم
        resourceConfigurations += listOf("ar", "en")
        ndk {
    abiFilters += listOf("armeabi-v7a", "arm64-v8a")
        }
        
    }

    buildTypes {
        debug {
            // ضغط الكود وحذف الأيقونات والموارد غير المستخدمة في نسخة البناء الحالية
           isMinifyEnabled = true
        isShrinkResources = false
            
 
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    packaging {
        resources {
            // حذف ملفات البيانات الزائدة من المكتبات لتخفيف الحجم
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.kotlin_module"
            )
        }
    }
}

dependencies {
    implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
implementation("com.alphacephei:vosk-android:0.3.47")
}
