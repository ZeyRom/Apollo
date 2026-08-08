plugins {
    id("java")
}

group = "com.uhcroles"
version = "1.0.0"

repositories {
    mavenCentral()
    // Spigot 1.8.8 API - same repo/coordinates the Apollo project itself builds against.
    maven("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    // Apollo's public Maven repository (see https://lunarclient.dev/apollo/downloads)
    maven("https://us-central1-maven.pkg.dev/mw-lunarclient-maven-repo/public")
}

dependencies {
    compileOnly("org.spigotmc:spigot-api:1.8.8-R0.1-SNAPSHOT")

    // Apollo API. The published jar (no classifier) already bundles every platform
    // variant - the per-platform "bukkit"/"bungee"/etc classifiers only exist as Gradle
    // project-configuration variants inside Apollo's own monorepo build, not as separate
    // Maven artifacts.
    compileOnly("com.lunarclient:apollo-api:1.2.8")

    // A 1.8.8 server has no Adventure on its classpath, but Apollo's Title/Notification/
    // Nametag APIs need real net.kyori.adventure.text.Component instances. We don't need
    // to bundle this ourselves: Apollo-Bukkit already ships and exposes it at runtime via
    // Bukkit's shared plugin classloader (the same compileOnly-only pattern Apollo's own
    // example plugins use) - this is compileOnly purely so javac can see the type.
    compileOnly("net.kyori:adventure-api:4.24.0")
}

tasks {
    compileJava {
        options.encoding = "UTF-8"
        options.release.set(17)
    }

    processResources {
        filesMatching("plugin.yml") {
            expand("version" to project.version)
        }
    }

    jar {
        archiveBaseName.set("UHCRoles")
    }
}
