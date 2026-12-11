repositories {
    mavenCentral()
}

dependencies {
    // The writer's API builds on the core's (Loadable, StructuraWriter): applications get it transitively
    api(project(":"))
    // The writer dumps and composes YAML itself; like the core, it keeps SnakeYAML out of its API
    implementation("org.yaml:snakeyaml:2.6")

    testImplementation(project(":"))
}
