plugins {
    `java-platform`
}

description = "Structura BOM (Bill of Materials)"

javaPlatform {
    allowDependencies()
}

dependencies {
    constraints {
        api(project(":"))                  // fr.traqueur.structura:structura-core
        api(project(":writer")) // fr.traqueur.structura:structura-writer
    }
}
