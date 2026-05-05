plugins {
    id("com.android.application")
}

android {
    namespace = "edu.rutgers.androidphotos"
    compileSdk = 36

    defaultConfig {
        applicationId = "edu.rutgers.androidphotos"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
}


dependencies {
    implementation("androidx.recyclerview:recyclerview:1.3.2")
}
