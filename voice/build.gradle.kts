plugins { alias(libs.plugins.kotlin.jvm); alias(libs.plugins.kotlin.serialization) }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(libs.serialization)
    // Same classes on both sides: the phone brings onnxruntime-android (same version), the tests bring the JVM build.
    compileOnly("com.microsoft.onnxruntime:onnxruntime:1.28.0"); testImplementation("com.microsoft.onnxruntime:onnxruntime:1.28.0")
    testImplementation(libs.junit)
}
tasks.test {
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; showStandardStreams = true }
    // Folder with ta/ and en/ (the files of models.json). Without it the tests that need the models are skipped.
    val models = providers.environmentVariable("VOICE_MODELS").orElse("")
    inputs.property("VOICE_MODELS", models)
}
