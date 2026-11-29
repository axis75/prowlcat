plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.example.prowlcat"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.example.prowlcat"
        minSdk = 26
        targetSdk = 35
        versionCode = 13
        versionName = "0.4.1"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isIncludeAndroidResources = true }
}
dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
}
tasks.withType<Test>().configureEach {
    systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2/")
    // pose sheets and README animation frames are written under build/
    systemProperty("previewDir", layout.buildDirectory.dir("previews").get().asFile.absolutePath)
    systemProperty("gifFramesDir", layout.buildDirectory.dir("readme-frames").get().asFile.absolutePath)
    // README animation frames are only rendered on request: ./gradlew testDebugUnitTest -PrenderGifs
    systemProperty("renderGifs", (project.findProperty("renderGifs") != null).toString())
}
