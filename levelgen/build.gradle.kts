import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

application {
    mainClass.set("com.ngstudio.solveblock.levelgen.MainKt")
    applicationDefaultJvmArgs = listOf("-Xmx8g")
}

val repoRoot: File = rootProject.projectDir

tasks.named<JavaExec>("run") {
    workingDir = repoRoot
}

tasks.test {
    workingDir = repoRoot
    maxHeapSize = "6g"
    // The full level-pack validation re-solves 12,000 levels; keep its output visible.
    testLogging { showStandardStreams = true }
}

dependencies {
    implementation(project(":engine"))
    testImplementation(libs.junit)
}
