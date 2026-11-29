import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release signing. Values come from keystore.properties in the repo root (gitignored), or else from
// environment variables. See README "Release signing". If neither is set, debug builds are unaffected
// and any release packaging task fails with an explanation.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.isFile) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? =
    keystoreProps.getProperty(key)?.takeIf { it.isNotBlank() } ?: System.getenv(env)?.takeIf { it.isNotBlank() }
val releaseStoreFile = signingValue("storeFile", "PROWLCAT_KEYSTORE_FILE")
val releaseStorePassword = signingValue("storePassword", "PROWLCAT_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "PROWLCAT_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "PROWLCAT_KEY_PASSWORD")
val missingSigning = listOf(
    "storeFile / PROWLCAT_KEYSTORE_FILE" to releaseStoreFile,
    "storePassword / PROWLCAT_KEYSTORE_PASSWORD" to releaseStorePassword,
    "keyAlias / PROWLCAT_KEY_ALIAS" to releaseKeyAlias,
    "keyPassword / PROWLCAT_KEY_PASSWORD" to releaseKeyPassword,
).filter { it.second == null }.map { it.first }
val releaseKeystore = releaseStoreFile?.let { rootProject.file(it) }
val releaseSigningProblem: String? = when {
    missingSigning.isNotEmpty() ->
        "Release signing is not configured. Missing: ${missingSigning.joinToString()}. " +
            "Create keystore.properties in the repo root (see README, \"Release signing\")."
    !releaseKeystore!!.isFile ->
        "Release keystore not found at ${releaseKeystore.absolutePath} (storeFile is resolved from the repo root)."
    else -> null
}
android {
    namespace = "io.github.axis75.prowlcat"
    compileSdk = 35
    defaultConfig {
        applicationId = "io.github.axis75.prowlcat"
        minSdk = 26
        targetSdk = 35
        versionCode = 16
        versionName = "0.6.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    signingConfigs {
        if (releaseSigningProblem == null) {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
        }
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
    // Store-listing images are only rendered on request: ./gradlew testDebugUnitTest -PrenderStore
    systemProperty("storeImagesDir", rootProject.file("fastlane/metadata/android/en-US/images").absolutePath)
    systemProperty("renderStore", (project.findProperty("renderStore") != null).toString())
}

// Fail release packaging with a clear message instead of silently producing an unsigned APK/AAB.
if (releaseSigningProblem != null) {
    val problem = releaseSigningProblem
    tasks.matching { it.name == "packageRelease" || it.name == "packageReleaseBundle" }.configureEach {
        doFirst { throw GradleException(problem) }
    }
}
