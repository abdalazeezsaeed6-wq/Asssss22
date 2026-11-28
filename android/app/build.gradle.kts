plugins {
    id("com.android.application")
}

android {
    namespace = "com.engineer.hesabat"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.engineer.hesabat"
        minSdk = 23
        targetSdk = 34
        versionCode = 1
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.12.1")
}

// Copy the original web app into the APK on every build so the Android
// package always contains the current repository version.
tasks.register<Copy>("syncWebAssets") {
    from(rootProject.projectDir.parentFile) {
        include("index.html", "manifest.json", "sw.js", "icon-192.png", "icon-512.png")
    }
    into(layout.projectDirectory.dir("src/main/assets/www"))
}

tasks.register<Copy>("syncLauncherIcon") {
    from(rootProject.projectDir.parentFile.resolve("icon-512.png"))
    into(layout.projectDirectory.dir("src/main/res/drawable-nodpi"))
    rename { "ic_launcher.png" }
}

tasks.named("preBuild").configure {
    dependsOn("syncWebAssets", "syncLauncherIcon")
}
