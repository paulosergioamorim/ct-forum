plugins {
    kotlin("jvm") version "2.4.21"
    kotlin("plugin.spring") version "2.4.21"
    kotlin("plugin.jpa") version "2.4.21"
    id("org.springframework.boot") version "4.2.0"
    id("io.spring.dependency-management") version "1.1.7"
    id("org.jlleitschuh.gradle.ktlint") version "14.2.0"
}

group = "br.edu.ctforum"
version = "0.0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(26)
    }
}

repositories {
    mavenCentral()
}

dependencyManagement {
    imports {
        mavenBom("org.springframework.modulith:spring-modulith-bom:2.2.0")
        mavenBom("software.amazon.awssdk:bom:2.60.0")
    }
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-webmvc")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("org.springframework.boot:spring-boot-starter-security")
    implementation("org.springframework.boot:spring-boot-starter-oauth2-resource-server")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-flyway")
    implementation("org.springframework.boot:spring-boot-starter-mail")
    implementation("org.flywaydb:flyway-database-postgresql")
    runtimeOnly("org.postgresql:postgresql")
    developmentOnly("org.springframework.boot:spring-boot-devtools")
    implementation("org.springdoc:springdoc-openapi-starter-webmvc-scalar:3.2.1")
    implementation("com.bucket4j:bucket4j_jdk17-core:8.23.0")
    implementation("org.springframework.modulith:spring-modulith-starter-jdbc")
    implementation("software.amazon.awssdk:s3")
    implementation("org.commonmark:commonmark:0.33.0")
    implementation("org.commonmark:commonmark-ext-gfm-tables:0.33.0")
    implementation("org.commonmark:commonmark-ext-gfm-strikethrough:0.33.0")
    implementation("org.commonmark:commonmark-ext-autolink:0.33.0")
    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("tools.jackson.module:jackson-module-kotlin")
    testImplementation("com.tngtech.archunit:archunit:1.5.1")
    testImplementation("org.springframework.modulith:spring-modulith-core")
    testImplementation("org.springframework.modulith:spring-modulith-events-core")
    testImplementation("org.springframework.boot:spring-boot-starter-webmvc-test")
    testImplementation("org.springframework.boot:spring-boot-starter-security-test")
    testImplementation("org.springframework.boot:spring-boot-testcontainers")
    testImplementation("org.testcontainers:testcontainers-postgresql")
    testImplementation("org.testcontainers:testcontainers-junit-jupiter")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

kotlin {
    compilerOptions {
        freeCompilerArgs.addAll("-Xjsr305=strict")
    }
}

tasks.named<org.springframework.boot.gradle.tasks.run.BootRun>("bootRun") {
    environment("FORUM_DOCS_ENABLED", "true")
    environment("FORUM_CORS_ALLOWED_ORIGINS", "http://localhost:5173")
}

tasks.withType<Test> {
    useJUnitPlatform()
    systemProperty(
        "openapi.file",
        layout.projectDirectory
            .file("openapi.json")
            .asFile.absolutePath,
    )
}

// Regenerates openapi.json from the running application context (see OpenApiContractTest).
tasks.register<Test>("updateOpenApi") {
    description = "Regenerates packages/api/openapi.json"
    group = "documentation"
    testClassesDirs = sourceSets["test"].output.classesDirs
    classpath = sourceSets["test"].runtimeClasspath
    useJUnitPlatform()
    filter { includeTestsMatching("br.edu.ctforum.integration.web.OpenApiContractTest") }
    systemProperty("openapi.update", "true")
    systemProperty(
        "openapi.file",
        layout.projectDirectory
            .file("openapi.json")
            .asFile.absolutePath,
    )
}

ktlint {
    version = "1.8.0"
}

// ktlint 1.8.0 is built against Kotlin 2.2.x; keep its compiler off the project's Kotlin 2.4 alignment.
configurations.matching { it.name == "ktlint" }.configureEach {
    resolutionStrategy.eachDependency {
        if (requested.group == "org.jetbrains.kotlin" && requested.name == "kotlin-compiler-embeddable") {
            useVersion("2.2.21")
        }
    }
}
