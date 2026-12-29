plugins { alias(libs.plugins.kotlin.jvm); alias(libs.plugins.kotlin.serialization) }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    api(libs.serialization)
    // Same classes on both sides: the phone brings tink-android, the tests bring tink for the JVM.
    compileOnly(libs.tink.java); testImplementation(libs.tink.java)
    testImplementation(libs.junit); testImplementation(libs.pdfbox.java)
}
tasks.test {
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL; showStandardStreams = true }
    listOf("FIRESTORE_EMULATOR_HOST", "FIREBASE_AUTH_EMULATOR_HOST").forEach { k -> inputs.property(k, providers.environmentVariable(k).orElse("")) }
}
