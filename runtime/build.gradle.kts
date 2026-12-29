plugins { alias(libs.plugins.android.library) }
android {
    namespace = "platelore.runtime"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    ndkVersion = "28.2.13676358"
    defaultConfig {
        minSdk = 28
        externalNativeBuild { cmake { arguments("-DANDROID_STL=c++_static", "-DCMAKE_BUILD_TYPE=Release"); targets("platelore") } }
        // Phones are arm64. The other one exists only for the virtual phone that runs the tests.
        ndk { abiFilters += (providers.gradleProperty("abis").orNull ?: "arm64-v8a").split(',') }
        consumerProguardFiles("keep.pro")
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.31.6" } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies { implementation(libs.coroutines) }
