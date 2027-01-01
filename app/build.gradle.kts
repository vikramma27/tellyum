plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.compose); alias(libs.plugins.kotlin.serialization); alias(libs.plugins.ksp) }
val key = providers.environmentVariable("SIGNING_FILE").orNull
val version = 4 to "1.3.0"
/** Only for the test of updating: where new versions are looked for. */ val updateFrom = providers.gradleProperty("updateFrom").orNull
android {
    namespace = "tellyum.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "io.github.vikramma27.tellyum"; minSdk = 28; targetSdk = 36
        versionCode = providers.gradleProperty("code").orNull?.toInt() ?: version.first; versionName = providers.gradleProperty("name").orNull ?: version.second; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // Not secrets: they only name the account service. Empty means the build has none, and the app says so.
        buildConfigField("String", "CLOUD_PROJECT", "\"${providers.gradleProperty("cloudProject").orNull ?: ""}\"")
        /** The new listener, for test builds only: app/src/main/kotlin/tellyum/app/ai/Listeners.kt. */ buildConfigField("boolean", "TINY_EARS", "${providers.gradleProperty("tinyEars").orNull == "true"}")
        buildConfigField("String", "CLOUD_KEY", "\"${providers.gradleProperty("cloudKey").orNull ?: ""}\"")
        buildConfigField("String", "UPDATE_FROM", "\"${updateFrom ?: providers.gradleProperty("releasesAt").orNull ?: "https://github.com/vikramma27/tellyum/releases/"}\""); manifestPlaceholders["network"] = if (updateFrom != null) "@xml/network_test" else "@xml/network"
        ndk { abiFilters += (providers.gradleProperty("abis").orNull ?: "arm64-v8a").split(',') }
    }
    signingConfigs { if (key != null) create("release") { storeFile = file(key); storeType = "PKCS12"; storePassword = System.getenv("SIGNING_PASSWORD"); keyAlias = System.getenv("SIGNING_ALIAS") ?: "tellyum"; keyPassword = System.getenv("SIGNING_PASSWORD") } }
    buildTypes { /* Has another key, so no published version can go over it. */ debug { buildConfigField("String", "UPDATE_FROM", "\"https://127.0.0.1:1/\"") }; release { isMinifyEnabled = true; isShrinkResources = true; proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "keep.pro"); if (key != null) signingConfig = signingConfigs.getByName("release") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
    androidResources { noCompress += listOf("webp", "tfc") }
    packaging { resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/**") }
    lint { checkReleaseBuilds = false }
}
ksp { arg("room.schemaLocation", "$projectDir/schemas") }
dependencies {
    implementation(project(":core")); implementation(project(":runtime")); implementation(project(":voice")); implementation("com.microsoft.onnxruntime:onnxruntime-android:1.28.0") /* The last version that does not report to Microsoft. From 1.29 on it carries telemetry that starts by itself. */
    implementation(platform(libs.compose.bom)); implementation(libs.compose.ui); implementation(libs.compose.foundation); implementation(libs.compose.material3); implementation(libs.activity.compose)
    implementation(libs.core.ktx); implementation(libs.lifecycle.compose); implementation(libs.lifecycle.process); implementation(libs.room.runtime); implementation(libs.room.ktx); ksp(libs.room.compiler)
    implementation(libs.work); implementation(libs.biometric); implementation(libs.serialization); implementation(libs.coroutines); implementation(libs.tink.android); implementation(libs.zxing); implementation(libs.camera.camera2); implementation(libs.camera.lifecycle); implementation(libs.camera.view); implementation(libs.pdfbox.android)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.compose.bom)); androidTestImplementation(libs.compose.ui.test); androidTestImplementation(libs.test.runner); androidTestImplementation(libs.test.ext); androidTestImplementation(libs.test.core); androidTestImplementation(libs.uiautomator); debugImplementation(libs.compose.ui.test.manifest)
}

// The licence page in the app is the same text as NOTICES.md, and the voices are the ones the voice module was tested with.
val notices = tasks.register<Copy>("notices") { into(layout.buildDirectory.dir("notices")); from(rootProject.file("NOTICES.md")) { into("papers"); rename { "licences.md" } }; from(rootProject.file("licences/all-texts.txt")) { into("papers") }; from(rootProject.file("releases/${version.second}/news.json")); from(rootProject.file("voice/ears.json")); from(rootProject.file("voice/models.json")) { rename { "voices.json" }; filter { it.replace("\"bytes\"", "\"size\"") } } }
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("notices").get().asFile)
tasks.configureEach { if (name.startsWith("merge") && name.endsWith("Assets") || name.startsWith("lint") || name.startsWith("generate") && name.contains("Lint")) dependsOn(notices) }
