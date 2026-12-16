// buildSrc resolves its plugins independently of the root project.
pluginManagement {
    repositories {
        maven {
            name = "GoogleMavenCentralKotlinMirror"
            url = uri("https://maven-central.storage-download.googleapis.com/maven2/")
            content { includeGroup("org.jetbrains.kotlin") }
        }
        gradlePluginPortal()
    }
}
