import com.vanniktech.maven.publish.JavaLibrary
import com.vanniktech.maven.publish.JavaPlatform
import com.vanniktech.maven.publish.JavadocJar
import com.vanniktech.maven.publish.MavenPublishBaseExtension
import com.vanniktech.maven.publish.SourcesJar

plugins {
    id("java-library")
    id("com.vanniktech.maven.publish") version "0.37.0"
}

// Published modules: Gradle project name → artifactId and description
val publishedModules = mapOf(
    "Structura" to ("structura-core" to "Hand-written YAML to immutable Java records: defaults, validation, " +
            "polymorphic types and errors that point at the line (core)"),
    "writer" to ("structura-writer" to "Writes Structura records back to YAML, keeping the comments of an " +
            "edited file"),
    "bom" to ("structura-bom" to "Structura Bill of Materials: aligns the versions of the Structura modules"),
)

allprojects {
    group = "dev.traqueur.structura"
    version = property("version") as String

    apply {
        if (project.name != "bom")
            plugin("java-library")
        // example is a runnable demo, not a published artifact
        if (project.name in publishedModules) {
            plugin("com.vanniktech.maven.publish")
            if (project.name != "bom")
                plugin("jacoco")
        }
    }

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
        }

        // Compile against the Java 21 API whatever the JDK running the build (the CI also builds on 25)
        tasks.withType<JavaCompile>().configureEach {
            options.release.set(targetJavaVersion)
            // The classes deprecated for 3.0 are still used by Structura itself until they move to internal
            // packages: their removal warnings are meant for applications, not for this build
            options.compilerArgs.add("-Xlint:-removal")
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
                // The internal packages are not part of the API: the published Javadoc leaves them out
                exclude("**/internal/**")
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

    // Maven Central (Central Portal) and the POM, for every published module.
    // Credentials and signing key come from Gradle properties, in the CI from the environment:
    // ORG_GRADLE_PROJECT_mavenCentralUsername, ORG_GRADLE_PROJECT_mavenCentralPassword,
    // ORG_GRADLE_PROJECT_signingInMemoryKey, ORG_GRADLE_PROJECT_signingInMemoryKeyPassword.
    plugins.withId("com.vanniktech.maven.publish") {
        val (artifact, summary) = publishedModules.getValue(project.name)
        configure<MavenPublishBaseExtension> {
            // The bom applies java-platform in its own script, after this block runs
            plugins.withId("java-platform") {
                configure(JavaPlatform())
            }
            plugins.withId("java-library") {
                configure(JavaLibrary(javadocJar = JavadocJar.Javadoc(), sourcesJar = SourcesJar.Sources()))
            }

            coordinates(project.group.toString(), artifact, project.version.toString())
            publishToMavenCentral()
            // Signed when a key is given: always in the release workflow, never needed for a local build
            if (providers.gradleProperty("signingInMemoryKey").isPresent) {
                signAllPublications()
            }

            pom {
                name.set(artifact)
                description.set(summary)
                inceptionYear.set("2024")
                url.set("https://github.com/Traqueur-dev/Structura")
                licenses {
                    license {
                        name.set("MIT License")
                        url.set("https://opensource.org/licenses/MIT")
                        distribution.set("repo")
                    }
                }
                developers {
                    developer {
                        id.set("traqueur")
                        name.set("Traqueur")
                        url.set("https://github.com/Traqueur-dev")
                    }
                }
                scm {
                    connection.set("scm:git:git://github.com/Traqueur-dev/Structura.git")
                    developerConnection.set("scm:git:ssh://git@github.com/Traqueur-dev/Structura.git")
                    url.set("https://github.com/Traqueur-dev/Structura")
                }
                issueManagement {
                    system.set("GitHub")
                    url.set("https://github.com/Traqueur-dev/Structura/issues")
                }
            }
        }
    }
}

// ───────────────────────────── Core module (root project) ─────────────────────────────

dependencies {
    api("org.yaml:snakeyaml:2.6")
}
