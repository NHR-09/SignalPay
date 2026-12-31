tasks.register<Delete>("clean") {
    delete(layout.buildDirectory, project(":app").layout.buildDirectory)
}
