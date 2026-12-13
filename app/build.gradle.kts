plugins {
    id("com.android.application") version "9.2.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
}
android {
    namespace = "com.oleksandrhutsul.audioroute"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.oleksandrhutsul.audioroute"
        val lab = providers.gradleProperty("lab").isPresent
        val protocol = providers.gradleProperty("protocol").isPresent
        if (protocol) applicationIdSuffix = ".protocol" else if (lab) applicationIdSuffix = ".lab"
        manifestPlaceholders["appLabel"] = if (protocol) "AudioRoute Protocol" else if (lab) "AudioRoute Lab" else "AudioRoute"
        minSdk = 31
        targetSdk = 37
        versionCode = 3
        versionName = "0.3.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    buildFeatures { compose = true; buildConfig = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.05.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.navigation:navigation-compose:2.9.8")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")
    implementation("androidx.datastore:datastore-preferences:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16.1")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
}
tasks.withType<Test>().configureEach {
    maxHeapSize = "1536m"
    System.getenv("ROBOLECTRIC_JARS")?.let { systemProperty("robolectric.dependency.dir",it) }
}
