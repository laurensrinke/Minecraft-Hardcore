plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

group = "de.laurensrinke"
version = "0.1.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
}

// Pinned to the build MockBukkit was made against; a newer paper-api breaks MockBukkit's data loading.
val paperApi = "io.papermc.paper:paper-api:26.3.build.200-stable"

dependencies {
    compileOnly(paperApi)
    testImplementation(paperApi)
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v26.3:4.126.1")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.processResources {
    filesMatching("plugin.yml") { expand("version" to version) }
}

tasks.test {
    useJUnitPlatform()
}

// Local test server in run/: `gradlew runServer` downloads Paper and starts it with this plugin.
tasks.runServer {
    minecraftVersion("26.3")
    doFirst {
        val props = file("run/server.properties")
        if (!props.exists()) {
            props.parentFile.mkdirs()
            props.writeText("hardcore=true\ndifficulty=hard\n")
        }
    }
}
