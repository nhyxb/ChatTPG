import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val serverUrl = providers.gradleProperty("CHATTPG_SERVER_URL")
    .orElse(providers.environmentVariable("CHATTPG_SERVER_URL"))
    .orElse("http://127.0.0.1:8787").get().trimEnd('/')
val clientToken = providers.gradleProperty("CHATTPG_CLIENT_TOKEN")
    .orElse(providers.environmentVariable("CHATTPG_CLIENT_TOKEN")).orElse("").get()
val serverUri = URI(serverUrl)
require(serverUri.scheme in listOf("http", "https") && serverUri.host != null &&
    serverUri.userInfo == null && serverUri.query == null && serverUri.fragment == null && '$' !in serverUrl) {
    "CHATTPG_SERVER_URL 必须是完整的 HTTP(S) 地址，不含账号、查询参数和片段"
}
require(clientToken.all { it in '!'..'~' && it !in "\"\\$" }) { "客户端令牌请使用字母、数字或安全标点" }

android {
    namespace = "com.chatgpt.chattpg"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.chatgpt.chattpg"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 2
        versionName = "1.1.0"
        buildConfigField("String", "SERVER_URL", "\"$serverUrl\"")
        buildConfigField("String", "CLIENT_TOKEN", "\"$clientToken\"")
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
        }
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Locally installable, optimized build. Keep debug tooling out of frame measurements.
        create("optimized") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isMinifyEnabled = true
            isShrinkResources = true
            matchingFallbacks += "release"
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
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.coil.compose)
}
