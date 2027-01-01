plugins {
    id("com.gradleup.shadow")
}

// the dialog API needs a newer Paper and Java 21, the rest of the plugin runs on 1.16.5
val modern = sourceSets.create("modern") {
    compileClasspath += sourceSets.main.get().output
}

// Java 21 classes in the format of 17: Paper 1.16.5 on Java 21 takes them too and cannot read a newer one
tasks.named<JavaCompile>(modern.compileJavaTaskName) {
    options.release = null as Int?
    sourceCompatibility = "17"
    targetCompatibility = "17"
}
configurations.named(modern.compileClasspathConfigurationName) {
    attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 21)
}

// classes of the server itself that its API does not have: only to compile, not in the jar
val stubs = sourceSets.create("stubs")

// uses the Adventure and Netty of the server
val serverSide = sourceSets.create("server") { compileClasspath += stubs.output }

dependencies {
    val paper = "com.destroystokyo.paper:paper-api:1.16.5-R0.1-SNAPSHOT"
    val netty = "io.netty:netty-codec:4.1.50.Final"
    "stubsCompileOnly"(paper)
    "stubsCompileOnly"(netty)
    "serverCompileOnly"(paper)
    "serverCompileOnly"(netty)
    compileOnly(serverSide.output)
    compileOnly(stubs.output)
    testImplementation(serverSide.output)
    testImplementation(stubs.output)
    testImplementation(netty)
    "modernCompileOnly"("io.papermc.paper:paper-api:1.21.11-R0.1-SNAPSHOT")
    compileOnly(paper)
    compileOnly("com.gitlab.ruany:LiteBansAPI:0.3.5")
    implementation(project(":cheathunter-core"))
    implementation(project(":cheathunter-server"))
    implementation(project(":cheathunter-api"))
    implementation("com.google.code.gson:gson:2.10.1")
    implementation("net.kyori:adventure-text-serializer-gson:4.26.1")
    testImplementation(paper)
}

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("plugin.yml") { expand("version" to version) }
}

tasks.jar { enabled = false }

// 1.16.5 ships old versions of these libraries
tasks.shadowJar {
    archiveClassifier = "shaded"
    destinationDirectory = layout.buildDirectory.dir("shaded")
    mergeServiceFiles()
    from(rootProject.file("THIRD-PARTY-LICENSES")) { into("META-INF") }
    listOf("com.google.gson", "io.leangen", "net.kyori", "org.spongepowered", "org.yaml").forEach {
        relocate(it, "ch.zako.cheathunter.libs.$it")
    }
}

// added after shading: these classes use the libraries of the server
val pluginJar = tasks.register<Jar>("pluginJar") {
    from(zipTree(tasks.shadowJar.flatMap { it.archiveFile }))
    from(serverSide.output)
    from(modern.output) { into("META-INF/versions/21") }
    manifest { attributes("Multi-Release" to true) }
}

tasks.assemble { dependsOn(pluginJar) }
