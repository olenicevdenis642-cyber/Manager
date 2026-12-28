plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.fileplus.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.fileplus.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
        multiDexEnabled = true
    }

    packaging {
        resources {
            excludes += setOf("META-INF/DEPENDENCIES", "META-INF/LICENSE*", "META-INF/NOTICE*")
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
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.11.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("net.lingala.zip4j:zip4j:2.11.5")
    implementation("com.github.junrar:junrar:7.5.5")
    implementation("commons-net:commons-net:3.10.0")
    implementation("org.smali:dexlib2:2.5.2")
    implementation("com.android.tools.build:apksig:8.2.2")
    implementation("org.mozilla:rhino:1.7.14")
}
