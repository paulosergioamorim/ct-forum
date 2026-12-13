plugins {
    kotlin("jvm") version "2.4.21"
    id("io.gatling.gradle") version "3.16.1"
}

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(26)
    }
}

repositories {
    mavenCentral()
}
