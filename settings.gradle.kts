pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { google(); mavenCentral() }
}
rootProject.name = "tellyum"
listOf("core", "voice", "runtime", "app").filter { file("$it/build.gradle.kts").exists() }.forEach { include(":$it") }
