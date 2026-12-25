import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("jvm") version "2.4.21"
    application
}

group = "io.github.nikitasosnovski"
version = "0.1.0"
repositories { mavenCentral() }

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }
java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}
tasks.withType<JavaCompile>().configureEach { options.release.set(21) }

dependencies {
    implementation("io.modelcontextprotocol:kotlin-sdk-server:0.17.0")
    implementation("io.ktor:ktor-client-cio:3.6.1")
    implementation("com.microsoft.azure:msal4j:1.26.1")
    implementation("net.java.dev.jna:jna-platform:5.19.1")
    implementation("org.jsoup:jsoup:1.24.1")
    implementation("org.commonmark:commonmark:0.33.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.33.0")
    implementation("com.openhtmltopdf:openhtmltopdf-pdfbox:1.0.10")
    implementation("org.xerial:sqlite-jdbc:3.51.1.0")
    runtimeOnly("org.slf4j:slf4j-simple:2.0.17")
    testImplementation(kotlin("test-junit5"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.13.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testImplementation("io.ktor:ktor-client-mock:3.6.1")
}

application {
    mainClass.set("io.github.nikitasosnovski.onenote.MainKt")
    applicationDefaultJvmArgs = listOf("-Dorg.slf4j.simpleLogger.logFile=System.err", "--enable-native-access=ALL-UNNAMED")
}
tasks.test {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    systemProperty("app.classpath", sourceSets.main.get().runtimeClasspath.asPath)
}
tasks.named<JavaExec>("run") { standardInput = System.`in` }

// Gradle's explicit dependency list can exceed cmd.exe's 8191-character limit.
tasks.named("startScripts") {
    doLast {
        val script = layout.buildDirectory.file("scripts/OnenoteClaudeMCP.bat").get().asFile
        script.writeText(script.readText().replace(Regex("(?m)^set CLASSPATH=.*$")) { "set CLASSPATH=%APP_HOME%\\lib\\*" })
    }
}
