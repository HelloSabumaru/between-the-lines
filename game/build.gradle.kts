plugins {
    `java-library`
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(17))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

val gameChecks by tasks.registering(JavaExec::class) {
    dependsOn(tasks.testClasses)
    classpath = sourceSets.test.get().runtimeClasspath
    mainClass.set("com.betweenthelines.game.GameChecks")
}

tasks.check {
    dependsOn(gameChecks)
}

tasks.test {
    // The dependency-free harness is run by gameChecks on Gradle and on a standalone JDK.
    enabled = false
}
