plugins { id("com.android.application") }
android {
    namespace = "com.adikhandekar.streamy.remote"
    compileSdk = 37
    compileSdkMinor = 1
    defaultConfig {
        applicationId = "com.adikhandekar.streamy.remote.v1_1"
        minSdk = 26
        targetSdk = 36
        versionCode = 110
        versionName = "1.1"
    }
    signingConfigs {
        System.getenv("WISHY_KEYSTORE")?.let { path ->
            create("standalone") {
                storeFile = file(path)
                storePassword = System.getenv("WISHY_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("WISHY_KEY_ALIAS")
                keyPassword = System.getenv("WISHY_KEY_PASSWORD")
            }
        }
    }
    buildTypes { release { signingConfig = signingConfigs.findByName("standalone") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    testImplementation("junit:junit:4.13.2")
    implementation("com.google.zxing:core:3.5.3")
}
