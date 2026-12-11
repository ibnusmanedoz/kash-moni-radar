// :server — Radar Pro server alerts (v2.0). Plain Kotlin/JVM: it runs the SAME alert engine as the
// phone (core + the data layer's feeds and engine, compiled here for the JVM), for every Pro user,
// and delivers fires to Telegram. One fat jar: java -Xmx256m -jar radar-server.jar
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(17)
    // The data layer has no Android imports: reuse its feeds, stores and engine as-is.
    sourceSets["main"].kotlin.srcDir("../data/src/main/kotlin")
}

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)
    implementation(libs.okhttp.doh)
    testImplementation(libs.junit)
}

tasks.register<Jar>("fatJar") {
    archiveFileName.set("radar-server.jar")
    destinationDirectory.set(layout.buildDirectory.dir("dist"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest { attributes["Main-Class"] = "com.kashmoni.radar.server.MainKt" }
    from(sourceSets.main.get().output)
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") }.map { zipTree(it) } })
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/versions/9/module-info.class")
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("passed", "failed", "skipped")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}
