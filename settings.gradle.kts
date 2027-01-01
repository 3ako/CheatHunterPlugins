dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://jitpack.io") { content { includeGroup("com.gitlab.ruany") } }
    }
}

rootProject.name = "cheathunter-plugins"
include("cheathunter-core", "cheathunter-velocity", "cheathunter-api", "cheathunter-paper", "cheathunter-server")
