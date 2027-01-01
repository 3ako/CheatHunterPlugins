plugins {
    id("com.gradleup.shadow")
}

// classes of the proxy itself that its API does not have: only to compile, not in the jar
val stubs = sourceSets.create("stubs")

dependencies {
    val velocity = "com.velocitypowered:velocity-api:3.4.0"
    val netty = "io.netty:netty-codec:4.1.118.Final"
    compileOnly(velocity)
    // the proxy brings it
    compileOnly(netty)
    "stubsCompileOnly"(velocity)
    "stubsCompileOnly"(netty)
    compileOnly(stubs.output)
    annotationProcessor(velocity)
    implementation(project(":cheathunter-core"))
    implementation(project(":cheathunter-api"))
    testImplementation(velocity)
    testImplementation(netty)
}

tasks.jar { enabled = false }

tasks.shadowJar { archiveClassifier = "" }
