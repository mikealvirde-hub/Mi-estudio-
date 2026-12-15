plugins {
    id("com.android.application") version "8.13.0"
    id("org.jetbrains.kotlin.android") version "2.2.21"
}
android {
    namespace = "com.mike.studio"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.mike.studio"
        minSdk = 31
        targetSdk = 34
        versionCode = 13
        versionName = "6.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { jvmToolchain(17) }
dependencies { implementation("com.github.pedroSG94.RootEncoder:library:2.6.7") }
