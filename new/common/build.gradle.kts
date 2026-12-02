plugins {
    java
}

val minecraftTarget = extra["minecraftTarget"] as String
val targetPlatform = providers.gradleProperty("target_platform").orElse("all").get()
if (minecraftTarget != "1.21.11" || targetPlatform != "all") {
    layout.buildDirectory.set(layout.projectDirectory.dir("build/targets/$minecraftTarget/$targetPlatform"))
}

java {
    withSourcesJar()
}

tasks.compileJava {
    options.release.set(17)
}

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.14.1")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}
