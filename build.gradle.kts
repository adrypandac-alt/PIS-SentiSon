// Proyecto de PRUEBA en JVM. En la app Android solo se copian los paquetes de src/main (ver android/).
plugins {
    kotlin("jvm") version "2.1.21"
    application
}
application { mainClass.set("com.sentison.demo.DemoKt") }
repositories { mavenCentral() }
dependencies {
    implementation("com.couchbase.lite:couchbase-lite-java:4.1.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
    testImplementation(kotlin("test"))
}
tasks.test { useJUnitPlatform(); testLogging { events("passed", "failed"); showStandardStreams = false } }
