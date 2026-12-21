plugins {
    alias(libs.plugins.kotlin.jvm)
}

dependencies {
    api(libs.kotlinx.datetime)

    testImplementation(libs.kotlin.test)
    testImplementation(libs.junit)
    // Nur für Tests: Seed-JSON lesen, um den Generator gegen die echte Übungsdatenbank zu prüfen.
    testImplementation("org.json:json:20240303")
}

tasks.test {
    useJUnit()
}
