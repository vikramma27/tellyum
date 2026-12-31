plugins { alias(libs.plugins.kotlin.jvm); alias(libs.plugins.kotlin.serialization); application }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
sourceSets.main { kotlin.srcDirs("src", "../../../core/src/main/kotlin", "../../../voice/src/main/kotlin"); resources.srcDirs("../../../core/src/main/resources", "../../../voice/src/main/resources") }
dependencies { implementation(libs.serialization); implementation(libs.tink.java); implementation("com.microsoft.onnxruntime:onnxruntime:1.28.0") }
application { mainClass.set("hearing.MainKt") }
