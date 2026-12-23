plugins { id("com.android.application") }
android {
    namespace = "com.adikhandekar.streamy.remote"
    compileSdk = 37
    compileSdkMinor = 1
    defaultConfig {
        applicationId = "com.adikhandekar.streamy.remote.v1"
        minSdk = 26
        targetSdk = 36
        versionCode = 100
        versionName = "1.0"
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
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.3")
}
