plugins {
    id("com.android.application")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.winningproductfinder"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.winningproductfinder"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }
}
dependencies {
    implementation(platform("com.google.firebase:firebase-bom:34.5.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-firestore")
}
