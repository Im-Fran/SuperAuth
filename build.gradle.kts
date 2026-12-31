import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.5.0"
    id("com.gradleup.shadow") version "9.6.1"
}

group = "cl.franciscosolis"

kotlin {
    jvmToolchain(25)
    compilerOptions.jvmTarget = JvmTarget.JVM_25
}

val simpleCoreApi = "0.3.0-SNAPSHOT"
val paperApi = "26.3.build.278-stable"
val spigotApi = "26.3-R0.1-SNAPSHOT"
// The one Paper ships: src/server is compiled against both.
val adventure = "5.2.0"

// Two jars out of one code base: `main` is Paper, Velocity and BungeeCord; `spigot` is Spigot.
// src/server is what both servers share, and only uses the Bukkit API.
val spigot: SourceSet by sourceSets.creating
val spigotTest: SourceSet by sourceSets.creating {
    compileClasspath += spigot.output
    runtimeClasspath += spigot.output
}

kotlin.sourceSets {
    main { kotlin.srcDir("src/server/kotlin") }
    named("spigot") {
        kotlin.srcDirs("src/server/kotlin", "src/main/kotlin")
        // Of src/main, only what is not tied to a platform.
        kotlin.exclude("cl/franciscosolis/superauth/paper/**", "**/velocity/**", "**/bungee/**")
    }
}

configurations["spigotTestImplementation"].extendsFrom(configurations["spigotImplementation"])

dependencies {
    // compileOnly: SimpleCoreAPI is installed on the server and provides kotlin-stdlib.
    compileOnly("cl.franciscosolis.dev:simplecoreapi-paper:$simpleCoreApi")
    compileOnly("cl.franciscosolis.dev:simplecoreapi-velocity:$simpleCoreApi")
    compileOnly("cl.franciscosolis.dev:simplecoreapi-bungee:$simpleCoreApi")
    compileOnly("io.papermc.paper:paper-api:$paperApi")
    // Of the server: the handshake of premium mode on a server without a proxy.
    compileOnly("io.netty:netty-transport:4.2.22.Final")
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

    "spigotCompileOnly"(kotlin("stdlib"))
    "spigotCompileOnly"("cl.franciscosolis.dev:simplecoreapi-spigot:$simpleCoreApi")
    "spigotCompileOnly"("org.spigotmc:spigot-api:$spigotApi")
    "spigotCompileOnly"("org.apache.logging.log4j:log4j-core:2.26.1")
    // Spigot has no Adventure: it goes inside the jar, relocated.
    listOf("api", "text-minimessage", "text-serializer-gson", "text-serializer-legacy", "text-serializer-plain").forEach {
        "spigotImplementation"("net.kyori:adventure-$it:$adventure")
    }

    "spigotTestImplementation"(kotlin("test-junit5"))
    "spigotTestImplementation"("org.spigotmc:spigot-api:$spigotApi")
    "spigotTestImplementation"("org.junit.jupiter:junit-jupiter:6.1.3")
    "spigotTestRuntimeOnly"("org.junit.platform:junit-platform-launcher")
}

val spigotJar by tasks.registering(ShadowJar::class) {
    archiveClassifier = "spigot"
    from(spigot.output)
    configurations = listOf(project.configurations["spigotRuntimeClasspath"])
    // Spigot ships gson, and SimpleCoreAPI provides Kotlin.
    dependencies {
        exclude(dependency("com.google.code.gson:gson:.*"))
        exclude(dependency("com.google.errorprone:.*:.*"))
        exclude(dependency("org.jetbrains.*:.*:.*"))
        exclude(dependency("org.jetbrains:annotations:.*"))
    }
    relocate("net.kyori", "cl.franciscosolis.superauth.libs.kyori")
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/maven/**")
    mergeServiceFiles()
}

// The shadow plugin only adds the task above: the Paper jar stays as it was.
tasks.named("shadowJar") { enabled = false }

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching(listOf("paper-plugin.yml", "velocity-plugin.json", "bungee.yml")) { expand(props) }
}

tasks.named<ProcessResources>("processSpigotResources") {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("plugin.yml") { expand(props) }
}

val spigotTests by tasks.registering(Test::class) {
    testClassesDirs = spigotTest.output.classesDirs
    classpath = spigotTest.runtimeClasspath
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }
tasks.check { dependsOn(spigotTests) }
tasks.assemble { dependsOn(spigotJar) }
