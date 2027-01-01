dependencies {
    implementation(project(":cheathunter-api"))
    implementation(project(":cheathunter-core"))
    testImplementation("com.google.code.gson:gson:2.10.1")
    implementation("org.spongepowered:configurate-yaml:4.1.2")
    implementation("net.kyori:adventure-text-minimessage:4.26.1")
    compileOnly("org.slf4j:slf4j-api:2.0.17")
    testImplementation("org.slf4j:slf4j-api:2.0.17")
}
