// The app's own Tamil listener and its rules for sentences, taken from their folders as they are, for the hearing test.
pluginManagement { repositories { mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { mavenCentral() }; versionCatalogs { create("libs") { from(files("../../../gradle/libs.versions.toml")) } } }
rootProject.name = "hearing"
