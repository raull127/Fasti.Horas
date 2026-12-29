import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

val cloudApiBaseUrl: String = localProps
    .getProperty("CLOUD_API_BASE_URL", "")
    .trim()
    .trimEnd('/')
    .replace("\"", "")

android {
    namespace = "com.graficasbk.app"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.graficasbk.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 19
        versionName = "3.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "CLOUD_API_BASE_URL", "\"$cloudApiBaseUrl\"")
    }

    flavorDimensions += "role"
    productFlavors {
        create("user") {
            dimension = "role"
            buildConfigField("boolean", "CLOUD_SYNC_ENABLED", "true")
            buildConfigField("boolean", "CLOUD_UPLOAD_ENABLED", "false")
            buildConfigField("boolean", "IN_APP_UPDATE_ENABLED", "true")
        }
        create("admin") {
            dimension = "role"
            buildConfigField("boolean", "CLOUD_SYNC_ENABLED", "true")
            buildConfigField("boolean", "CLOUD_UPLOAD_ENABLED", "true")
            buildConfigField("boolean", "IN_APP_UPDATE_ENABLED", "false")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.play.services.mlkit.document.scanner)
    implementation(libs.androidx.exifinterface)
    implementation(libs.mlkit.text.recognition)
    implementation(libs.okhttp)

    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)


}