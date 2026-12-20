plugins { id("com.android.application") }
android {
    namespace = "com.adikhandekar.streamy.gecko"
    compileSdk = 37
    compileSdkMinor = 2
    defaultConfig {
        applicationId = "com.adikhandekar.streamy.gecko"
        minSdk = 28
        targetSdk = 36
        versionCode = 1
        versionName = "0.1"
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
    }
}
dependencies { implementation("org.mozilla.geckoview:geckoview:162.0.20261214154921") }
val filters = tasks.register<Copy>("copyFilters") {
    from(rootProject.file("app/src/main/assets/blocklist.txt"))
    into(layout.buildDirectory.dir("generated/filters/blocker"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/filters").get().asFile)
tasks.named("preBuild") { dependsOn(filters) }
