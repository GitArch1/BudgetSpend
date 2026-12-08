plugins {
    id("com.android.application") version "8.5.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.20" apply false
}

// The project lives in OneDrive; build output (hundreds of MB) goes outside it so syncing doesn't lock files.
allprojects {
    layout.buildDirectory.set(file("${System.getProperty("user.home")}/.localledger-build/${project.name}"))
}
