import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import org.springframework.boot.gradle.tasks.bundling.BootJar

plugins {
	id("org.springframework.boot")
	id("io.spring.dependency-management")
	kotlin("jvm")
	kotlin("plugin.spring")
	jacoco
	"java-library"
}

group = "io.sireto.cardano_cli"
version = "0.0.1-SNAPSHOT"
java.sourceCompatibility = JavaVersion.VERSION_11

repositories {
	mavenCentral()
	maven(url = "https://jitpack.io")
	maven (url = "https://artifactory.sireto.com/artifactory/libs")
}

dependencies {
	// web springboot started
	implementation("org.springframework.boot:spring-boot-starter-web")
	// script executor
	implementation("io.sireto.spring:script-executor:0.2")
	// object  mapper jackson
	implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
	//kotlin
	implementation("org.jetbrains.kotlin:kotlin-reflect")
	implementation("org.jetbrains.kotlin:kotlin-stdlib-jdk8")
	// test
	testImplementation("org.springframework.boot:spring-boot-starter-test")
	testImplementation("org.springframework.security:spring-security-test")
	// swagger
	implementation("io.springfox:springfox-swagger2:2.9.2")
	implementation("io.springfox:springfox-swagger-ui:2.9.2")
	//sentry
	implementation ("io.sentry:sentry-spring-boot-starter:3.2.0")
	// H2 database for test
	testImplementation("com.h2database:h2:1.4.200")
	// gson
	implementation("com.google.code.gson:gson:2.8.6")
	// commons io
	implementation("commons-io:commons-io:2.10.0")
	// spring context
	implementation("org.springframework:spring-context-support")
	//lombok
	implementation("org.projectlombok:lombok")
}

tasks.withType<KotlinCompile> {
	kotlinOptions {
		freeCompilerArgs = listOf("-Xjsr305=strict")
		jvmTarget = "11"
	}
}

tasks.withType<Test> {
	useJUnitPlatform()
}

tasks.getByName<BootJar>("bootJar") {
	enabled = false
}

tasks.getByName<Jar>("jar") {
	enabled = true
}

tasks.register("prepareKotlinBuildScriptModel"){}