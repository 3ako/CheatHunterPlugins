dependencies {
    implementation(project(":cheathunter-api"))
    val provided = listOf(
        "com.google.code.gson:gson:2.10.1",
        "org.spongepowered:configurate-yaml:4.1.2",
        "org.slf4j:slf4j-api:2.0.17",
    )
    provided.forEach {
        compileOnly(it)
        testImplementation(it)
    }
}

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("cheathunter-version.txt") { expand("version" to version) }
}
