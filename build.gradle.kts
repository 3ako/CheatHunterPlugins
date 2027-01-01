plugins {
    id("com.diffplug.spotless") version "8.12.0" apply false
    id("com.gradleup.shadow") version "9.6.1" apply false
}

subprojects {
    apply(plugin = "java")
    apply(plugin = "com.diffplug.spotless")

    group = "ch.zako"
    version = rootProject.version

    extensions.configure<JavaPluginExtension> {
        toolchain.languageVersion = JavaLanguageVersion.of(21)
    }

    dependencies {
        "testImplementation"("org.junit.jupiter:junit-jupiter:5.11.4")
        "testRuntimeOnly"("org.junit.platform:junit-platform-launcher")
    }

    extensions.configure<SourceSetContainer> {
        configureEach {
            val lombok = "org.projectlombok:lombok:1.18.48"
            dependencies.add(compileOnlyConfigurationName, lombok)
            dependencies.add(compileOnlyConfigurationName, "jakarta.annotation:jakarta.annotation-api:2.1.1")
            dependencies.add(annotationProcessorConfigurationName, lombok)
        }
    }

    extensions.configure<com.diffplug.gradle.spotless.SpotlessExtension> {
        java {
            palantirJavaFormat()
            removeUnusedImports()
            formatAnnotations()
        }
    }

    tasks.withType<Test>().configureEach { useJUnitPlatform() }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release = 17
    }
}
