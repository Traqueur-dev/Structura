repositories {
    mavenCentral()
}

dependencies {
    // Brings the core API and snakeyaml (declared as `api` in the core) transitively
    api(project(":"))

    testImplementation(project(":"))
}
