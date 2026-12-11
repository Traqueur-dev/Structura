plugins {
    `java-platform`
}

description = "Structura BOM (Bill of Materials)"

javaPlatform {
    allowDependencies()
}

dependencies {
    constraints {
        api(project(":"))        // dev.traqueur.structura:structura-core
        api(project(":writer"))  // dev.traqueur.structura:structura-writer
    }
}
