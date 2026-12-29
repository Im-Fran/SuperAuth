import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.5.0"
}

group = "cl.franciscosolis"

kotlin {
    jvmToolchain(25)
    compilerOptions.jvmTarget = JvmTarget.JVM_25
}

val simpleCoreApi = "0.3.0-SNAPSHOT"
val paperApi = "26.3.build.278-stable"

dependencies {
    // compileOnly: SimpleCoreAPI is installed on the server and provides kotlin-stdlib.
    compileOnly("cl.franciscosolis.dev:simplecoreapi-paper:$simpleCoreApi")
    compileOnly("cl.franciscosolis.dev:simplecoreapi-velocity:$simpleCoreApi")
    compileOnly("cl.franciscosolis.dev:simplecoreapi-bungee:$simpleCoreApi")
    compileOnly("io.papermc.paper:paper-api:$paperApi")
    // Of the server: the handshake of premium mode on a server without a proxy.
    compileOnly("io.netty:netty-transport:4.2.16.Final")
    compileOnly("com.velocitypowered:velocity-api:4.4.1")
    compileOnly("org.apache.logging.log4j:log4j-core:2.26.1")
    compileOnly("net.md-5:bungeecord-api:26.1-R0.1-SNAPSHOT")

    testImplementation(kotlin("test"))
    testImplementation("cl.franciscosolis.dev:simplecoreapi-core:$simpleCoreApi")
    testImplementation("io.papermc.paper:paper-api:$paperApi")
    testImplementation("org.apache.logging.log4j:log4j-core:2.26.1")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.134.1")
    testImplementation("org.junit.jupiter:junit-jupiter:6.1.3")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.55.0.0")
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching(listOf("paper-plugin.yml", "velocity-plugin.json", "bungee.yml")) { expand(props) }
}

tasks.test {
    useJUnitPlatform()
}
