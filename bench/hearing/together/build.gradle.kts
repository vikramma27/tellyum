plugins { alias(libs.plugins.kotlin.jvm); alias(libs.plugins.kotlin.serialization); application }
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
sourceSets.main { kotlin.srcDirs("src", "../../../core/src/main/kotlin"); resources.srcDirs("../../../core/src/main/resources") }
dependencies { implementation(libs.serialization); implementation(libs.tink.java) }
application { mainClass.set("together.MainKt") }
