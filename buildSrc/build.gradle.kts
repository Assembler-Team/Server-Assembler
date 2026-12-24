// Plain Java on the Gradle API: nothing to download, and shared by the three loader build scripts.
plugins {
    java
}

dependencies {
    implementation(gradleApi())
}
