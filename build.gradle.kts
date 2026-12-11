plugins {
    id("java-library")
    id("maven-publish")
}

allprojects {
    group = "fr.traqueur.structura"
    version = property("version") as String

    apply {
        if (project.name != "bom")
            plugin("java-library")
        // example is a runnable demo, not a published artifact
        if (project.name != "example") {
            plugin("maven-publish")
            if (project.name != "bom")
                plugin("jacoco")
        }
    }

    // CI override: version becomes the short commit sha when building from the pipeline
    System.getProperty("github.sha")?.let { version = it }

    repositories {
        mavenCentral()
    }

    if (project.name != "bom") {

        dependencies {
            testImplementation("org.junit.jupiter:junit-jupiter:6.1.0")
            // Gradle 9 no longer auto-provisions the JUnit Platform launcher; declare it explicitly.
            testRuntimeOnly("org.junit.platform:junit-platform-launcher:6.1.0")
        }

        val targetJavaVersion = 21
        java {
            val javaVersion = JavaVersion.toVersion(targetJavaVersion)
            sourceCompatibility = javaVersion
            targetCompatibility = javaVersion
            if (JavaVersion.current() < javaVersion) {
                toolchain.languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
            }
            withSourcesJar()
            withJavadocJar()
        }

        // Compile against the Java 21 API whatever the JDK running the build (the CI also builds on 25)
        tasks.withType<JavaCompile>().configureEach {
            options.release.set(targetJavaVersion)
        }

        // A stable module name for JPMS users until the modules declare one themselves
        val moduleName = when (project.name) {
            rootProject.name -> "fr.traqueur.structura"
            else -> "fr.traqueur.structura.${project.name}"
        }
        tasks.named<Jar>("jar") {
            manifest {
                attributes["Automatic-Module-Name"] = moduleName
                attributes["Implementation-Version"] = project.version.toString()
            }
        }

        tasks.test {
            useJUnitPlatform()
            jvmArgs = listOf("-XX:+EnableDynamicAgentLoading")

            reports {
                html.required.set(true)
                junitXml.required.set(true)
            }

            testLogging {
                showStandardStreams = true
                events("passed", "skipped", "failed", "standardOut", "standardError")
                exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
            }
        }

        // A published module documents its whole public API: a Javadoc warning fails the build
        if (project.name != "example") {
            tasks.withType<Javadoc>().configureEach {
                (options as StandardJavadocDocletOptions).addBooleanOption("Werror", true)
            }

            // Coverage report (build/reports/jacoco), produced after every test run
            tasks.test {
                finalizedBy("jacocoTestReport")
            }
            tasks.named<JacocoReport>("jacocoTestReport") {
                reports {
                    xml.required.set(true)
                    html.required.set(true)
                }
            }
        }
    }

    // Centralized groupez publishing repository for any module applying maven-publish
    plugins.withId("maven-publish") {
        configure<PublishingExtension> {
            repositories {
                maven {
                    val repo = System.getProperty("repository.name", "snapshots")
                    name = "groupez${repo.replaceFirstChar { it.uppercase() }}"
                    url = uri("https://repo.groupez.dev/${repo.lowercase()}")
                    credentials {
                        username = (findProperty("${name}Username") as String?) ?: System.getenv("MAVEN_USERNAME")
                        password = (findProperty("${name}Password") as String?) ?: System.getenv("MAVEN_PASSWORD")
                    }
                    authentication {
                        create("basic", BasicAuthentication::class)
                    }
                }
            }
        }
    }
}

// ───────────────────────────── Core module (root project) ─────────────────────────────

dependencies {
    api("org.yaml:snakeyaml:2.6")
}

publishing {
    publications {
        create<MavenPublication>("maven") {
            from(components["java"])

            groupId = project.group.toString()
            artifactId = "structura-core"
            version = project.version.toString()

            pom {
                name.set("structura-core")
                description.set("Type-safe YAML configuration library for Java 21+ (core)")
                url.set("https://github.com/Traqueur-dev/Structura")

                licenses {
                    license {
                        name.set("MIT License")
                        url.set("https://opensource.org/licenses/MIT")
                    }
                }

                developers {
                    developer {
                        id.set("traqueur")
                        name.set("Traqueur")
                    }
                }

                scm {
                    connection.set("scm:git:git://github.com/Traqueur-dev/Structura.git")
                    developerConnection.set("scm:git:ssh://github.com/Traqueur-dev/Structura.git")
                    url.set("https://github.com/Traqueur-dev/Structura")
                }
            }
        }
    }
}

// Aggregates the publish task of the root project and every publishable subproject
tasks.register("publishAll") {
    description = "Publishes all modules (core, writers, bom) to the Maven repository"
    group = "publishing"

    dependsOn(tasks.named("publish"))
    subprojects.forEach { sub ->
        sub.plugins.withId("maven-publish") {
            dependsOn(sub.tasks.named("publish"))
        }
    }
}
