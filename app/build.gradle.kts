plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val box64JniLibsDir = layout.buildDirectory.dir("generated/box64JniLibs/arm64-v8a").get().asFile.absolutePath

android {
    namespace = "dev.pcgame"
    compileSdk = 35

    defaultConfig {
        applicationId = "dev.pcgame"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "0.2.0"
        ndk { abiFilters += listOf("arm64-v8a") }
        externalNativeBuild {
            cmake {
                cppFlags += listOf("-std=c++20", "-Wall", "-Wextra", "-Werror")
                arguments += listOf(
                    "-DANDROID_STL=c++_shared",
                    "-DPCGAME_BOX64_PACKAGE_DIR=$box64JniLibsDir"
                )
            }
        }
    }

    sourceSets {
        getByName("main") {
            // CMake stages the pinned Box64 executable here during externalNativeBuild.
            jniLibs.srcDir(layout.buildDirectory.dir("generated/box64JniLibs"))
        }
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
