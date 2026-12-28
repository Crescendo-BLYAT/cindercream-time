// The Windows set is a build of its own, so the Android one never needs the desktop tools.
pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }
dependencyResolutionManagement { repositories { google(); mavenCentral() } }
rootProject.name = "CinderCreamTimeWindows"
