pluginManagement {
    repositories {
        google()
        // Espelho do Maven Central mantido pelo Google: o original limita acessos e derrubava o CI com erro 429.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Espelho do Maven Central mantido pelo Google: o original limita acessos e derrubava o CI com erro 429.
        maven("https://maven-central.storage-download.googleapis.com/maven2")
        mavenCentral()
    }
}
rootProject.name = "AgendaSalao"
include(":app")
