plugins {
    id("com.gradleup.shadow")
}

dependencies {
    val velocity = "com.velocitypowered:velocity-api:3.4.0"
    compileOnly(velocity)
    annotationProcessor(velocity)
    implementation(project(":cheathunter-core"))
    implementation(project(":cheathunter-api"))
    testImplementation(velocity)
}

tasks.jar { enabled = false }

tasks.shadowJar { archiveClassifier = "" }
