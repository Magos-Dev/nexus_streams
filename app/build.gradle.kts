plugins {
    id("com.android.application")
}

// Número da versão. Tag da release no GitHub = este número (tag v1 = release 1). Aumentar a cada APK novo.
val release = 1

android {
    namespace = "com.nexusstream.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.nexusstream.app"
        minSdk = 23
        targetSdk = 37
        versionCode = 100 + release  // o Android só aceita número que cresce; o app não usa este valor
        versionName = release.toString()
    }

    compileOptions {
        // Android 6 (API 23) não tem java.util.function e outras classes do Android 7: o Glide cai sem isto
        isCoreLibraryDesugaringEnabled = true
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.recyclerview:recyclerview:1.4.0")
    implementation("com.github.bumptech.glide:glide:4.16.0")
}
