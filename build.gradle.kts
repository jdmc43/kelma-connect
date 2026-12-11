// KelmaConnect: a Kelma Review desktop plugin, built as one .jar with no dependencies of its own.
plugins {
    java
}

// The version is the manifest's (src/main/resources/kelma-plugin.json), the one place it is written.
version = Regex("\"version\"\\s*:\\s*\"([^\"]+)\"")
    .find(file("src/main/resources/kelma-plugin.json").readText())!!.groupValues[1]

repositories {
    mavenCentral()
}

// Kelma Review's public plugin API (tech.kelma.plugin): the app provides it at run time, so it is compiled against
// and never packaged.
val api by sourceSets.creating

dependencies {
    compileOnly(api.output)
    testImplementation(api.output)
    testImplementation(platform("org.junit:junit-bom:5.11.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

// Kelma Review for desktop runs on Java 21; Java 17 bytecode loads there and on any later runtime.
tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.jar {
    archiveFileName.set("kelma-connect-${project.version}.jar")
}

tasks.test {
    useJUnitPlatform()
}
