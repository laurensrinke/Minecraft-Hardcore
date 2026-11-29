import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.OutputStream
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.time.Duration
import java.util.UUID
import kotlin.concurrent.thread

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
    // MockBukkit's UnimplementedOperationException makes JUnit skip a test, which would otherwise look like a pass.
    val skipped = mutableListOf<String>()
    addTestListener(object : TestListener {
        override fun beforeSuite(suite: TestDescriptor) {}
        override fun afterSuite(suite: TestDescriptor, result: TestResult) {}
        override fun beforeTest(test: TestDescriptor) {}
        override fun afterTest(test: TestDescriptor, result: TestResult) {
            if (result.resultType == TestResult.ResultType.SKIPPED) skipped += "${test.className}.${test.name}"
        }
    })
    doLast {
        if (skipped.isNotEmpty()) throw GradleException("Übersprungene Tests:\n" + skipped.joinToString("\n") { "  $it" })
    }
}

// Outside the repo so all worktrees share one EULA consent; the Paper jar itself is cached in the Gradle user home.
val runDir = file(System.getProperty("user.home") + "/.minecraft-hardcore-run")

fun requireEula() {
    val eula = runDir.resolve("eula.txt")
    if (!eula.exists() || !eula.readText().lines().any { it.trim() == "eula=true" }) {
        throw GradleException(
            "Minecraft-EULA nicht bestätigt. Lies https://aka.ms/MinecraftEULA und setze dann selbst " +
                "eula=true in $eula (Datei anlegen, falls sie fehlt)."
        )
    }
}

// Minimal RCON client: log in, send one command.
// shortcut: fixed request id and the command's reply is ignored, enough for "stop"; extend once a command's answer matters.
fun rcon(port: Int, password: String, command: String) {
    Socket("127.0.0.1", port).use { socket ->
        val out = socket.getOutputStream()
        val inp = DataInputStream(socket.getInputStream())
        fun send(type: Int, body: String) {
            val b = body.toByteArray()
            out.write(ByteBuffer.allocate(14 + b.size).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(10 + b.size).putInt(1).putInt(type).put(b).put(0).put(0).array())
            out.flush()
        }
        fun receive(): Int {
            val length = Integer.reverseBytes(inp.readInt())
            val id = Integer.reverseBytes(inp.readInt())
            inp.skipNBytes(length - 4L)
            return id
        }
        send(3, password)
        if (receive() == -1) throw GradleException("RCON-Login abgelehnt")
        send(2, command)
    }
}

// Local test server: `gradlew runServer` downloads Paper and starts it with this plugin.
tasks.runServer {
    minecraftVersion("26.3")
    runDirectory(runDir)
    doFirst {
        val props = runDir.resolve("server.properties")
        if (!props.exists()) {
            props.parentFile.mkdirs()
            props.writeText("hardcore=true\ndifficulty=hard\n")
        }
    }
}

// Starts real Paper with the fresh plugin, stops it after "Done" and fails on errors in the log.
val smokeTest by tasks.registering(xyz.jpenilla.runpaper.task.RunServer::class) {
    group = "verification"
    description = "Startet Paper mit dem Plugin in einer frischen Welt und prüft das Log."
    minecraftVersion("26.3")
    runDirectory(runDir)
    pluginJars(tasks.jar.flatMap { it.archiveFile })
    // Own world, plugin data and server.properties under smoke/, so the runServer world stays untouched.
    val smoke = runDir.resolve("smoke")
    args("--nogui", "--config", "smoke/server.properties", "--world-container", "smoke/worlds", "--plugins", "smoke/plugins")
    isIgnoreExitValue = true
    timeout = Duration.ofMinutes(12)
    val done = CountDownLatch(1)
    val rconPort = 25576
    doFirst {
        requireEula()
        smoke.deleteRecursively()
        smoke.mkdirs()
        // Paper rotates the log on start; deleting it first keeps a crash before logging from showing an old log.
        runDir.resolve("logs/latest.log").delete()
        // run-paper ignores standardInput, hence RCON for "stop".
        // shortcut: fixed ports and the shared logs/ in the run directory allow only one server at a time, give smoke its own working directory if parallel runs are needed.
        val password = UUID.randomUUID().toString()
        smoke.resolve("server.properties").writeText(
            "hardcore=true\ndifficulty=hard\nserver-port=25566\nenable-rcon=true\nrcon.port=$rconPort\nrcon.password=$password\n"
        )
        standardOutput = object : OutputStream() {
            val line = ByteArrayOutputStream()
            override fun write(b: Int) {
                System.out.write(b)
                if (b != '\n'.code) return line.write(b)
                if (line.toString().contains("Done (")) done.countDown()
                line.reset()
            }
        }
        // Without "Done", or if RCON fails, the task timeout below kills the server.
        thread(isDaemon = true) {
            if (done.await(10, TimeUnit.MINUTES)) {
                runCatching { rcon(rconPort, password, "stop") }.onFailure { logger.error("smokeTest: stop per RCON fehlgeschlagen: $it") }
            }
        }
    }
    doLast {
        val log = runDir.resolve("logs/latest.log")
        val bad = Regex("""[/ ]ERROR]|\bat de\.laurensrinke\.hardcore\.|de\.laurensrinke\.hardcore\.\w+(Exception|Error)|Kapelle: unbekannter Block-State""")
        val hits = if (log.exists()) log.readLines().filter { bad.containsMatchIn(it) } else emptyList()
        val problems = buildList {
            if (done.count > 0) add("Server hat kein „Done“ gemeldet.")
            val exit = executionResult.get().exitValue
            if (exit != 0) add("Server endete mit Exit-Code $exit.")
            if (hits.isNotEmpty()) add("Fehler im Log ($log):\n" + hits.joinToString("\n") { "  $it" })
        }
        if (problems.isNotEmpty()) throw GradleException("smokeTest gescheitert:\n" + problems.joinToString("\n"))
    }
}
