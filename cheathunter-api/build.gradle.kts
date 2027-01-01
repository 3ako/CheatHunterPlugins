plugins {
    `maven-publish`
    signing
}

java {
    withSourcesJar()
    withJavadocJar()
}

tasks.withType<Jar>().configureEach { from("LICENSE") { into("META-INF") } }

// the project writes no Javadoc on purpose, Central only needs the jar
tasks.javadoc { (options as StandardJavadocDocletOptions).addBooleanOption("Xdoclint:none", true) }

val staging = layout.buildDirectory.dir("central")

publishing {
    publications.create<MavenPublication>("api") {
        from(components["java"])
        groupId = "io.github.3ako"
        pom {
            name = "CheatHunter API"
            description = "Start CheatHunter checks and read their verdicts from Paper and Velocity plugins"
            url = "https://github.com/3ako/CheatHunterPlugins"
            licenses {
                license {
                    name = "MIT License"
                    url = "https://opensource.org/license/mit"
                }
            }
            developers {
                developer {
                    name = "CheatHunter"
                    url = "https://cheathunter.ru"
                }
            }
            scm {
                connection = "scm:git:https://github.com/3ako/CheatHunterPlugins.git"
                url = "https://github.com/3ako/CheatHunterPlugins"
            }
        }
    }
    repositories.maven(staging) { name = "staging" }
}

signing {
    useGpgCmd()
    sign(publishing.publications)
}

val cleanStaging = tasks.register<Delete>("cleanStaging") { delete(staging) }

tasks.withType<PublishToMavenRepository>().configureEach { dependsOn(cleanStaging) }

// uploaded by hand at central.sonatype.com
tasks.register<Zip>("centralBundle") {
    dependsOn("publishApiPublicationToStagingRepository")
    from(staging) { exclude("**/maven-metadata.xml*") }
    archiveFileName = "cheathunter-api-$version-central.zip"
    destinationDirectory = layout.buildDirectory.dir("libs")
}
