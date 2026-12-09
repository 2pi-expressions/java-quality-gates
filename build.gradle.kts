// SPDX-FileCopyrightText: 2026 The Java Quality Gates Authors
//
// SPDX-License-Identifier: Apache-2.0

plugins {
    id("com.2pi-expressions.gradle.build-identity")
    `maven-publish`
    signing
    `java-library`
    id("org.cyclonedx.bom") version "3.6.1" apply false
}

signing {
    val key = providers.environmentVariable("SIGNING_KEY")
    isRequired = key.isPresent
    if (key.isPresent) {
        useInMemoryPgpKeys(key.get(), providers.environmentVariable("SIGNING_PASSWORD").orElse("").get())
        sign(publishing.publications)
    }
}

group = "com.2pi-expressions.quality.gates"
apply(plugin = "org.cyclonedx.bom")

repositories {
    mavenCentral()
}

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
    withSourcesJar()
    withJavadocJar()
}

tasks.processResources {
    from("config") {
        include("errorprone.cfg", "pmd.xml", "pmd-package-access.xml", "spotbugs-exclude.xml", "humanizer.yml")
        into("com/twopiexpressions/quality/gates/profiles")
    }
}

dependencies {
    compileOnly("net.sourceforge.pmd:pmd-java:7.29.0")
    testImplementation("net.sourceforge.pmd:pmd-java:7.29.0")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:all", "-Werror"))
}

tasks.withType<Test>().configureEach {
    val testJava = providers.gradleProperty("testJava").map(String::toInt)
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(testJava.map(JavaLanguageVersion::of).orElse(java.toolchain.languageVersion))
    })
    systemProperty("twopi.qualityGates.projectDir", projectDir.absolutePath)
    useJUnitPlatform()
}

tasks.withType<Javadoc>().configureEach {
    javadocTool.set(project.extensions.getByType<JavaToolchainService>().javadocToolFor {
        languageVersion.set(JavaLanguageVersion.of(25))
        vendor.set(JvmVendorSpec.ADOPTIUM)
    })
    (options as StandardJavadocDocletOptions).addBooleanOption("-no-fonts", true)
    isFailOnError = true
}

tasks.withType<AbstractArchiveTask>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.withType<Jar>().configureEach {
    from(files("LICENSE", "NOTICE")) { into("META-INF") }
}

dependencyLocking {
    lockAllConfigurations()
}

tasks.named("check") {
    dependsOn("cyclonedxBom")
}

publishing {
    publications.create<MavenPublication>("library") {
        from(components["java"])
    }
}

allprojects {
    pluginManager.withPlugin("maven-publish") {
        extensions.configure<PublishingExtension> {
            repositories.maven {
                name = "releaseStaging"
                url = rootProject.layout.buildDirectory.dir("release-maven").get().asFile.toURI()
            }
        }
    }
}

tasks.register("stageMavenPublications") {
    group = "publishing"
    description = "Assembles the versioned artifacts in the local release Maven repository."
    dependsOn(provider {
        allprojects.flatMap { module ->
            module.tasks.withType<org.gradle.api.publish.maven.tasks.PublishToMavenRepository>()
                .filter { it.repository.name == "releaseStaging" }
        }
    })
}

allprojects {
    pluginManager.withPlugin("maven-publish") {
        extensions.configure<PublishingExtension> {
            publications.withType<MavenPublication>().configureEach {
                pom {
                    name.set(artifactId)
                    description.convention("Java Quality Gates")
                    url.set("https://github.com/2pi-expressions/java-quality-gates")
                    licenses {
                        license {
                            name.set("Apache License 2.0")
                            url.set("https://www.apache.org/licenses/LICENSE-2.0")
                        }
                    }
                    developers {
                        developer {
                            id.set("authors")
                            name.set("The Java Quality Gates Authors")
                        }
                    }
                    scm {
                        url.set("https://github.com/2pi-expressions/java-quality-gates")
                        connection.set("scm:git:https://github.com/2pi-expressions/java-quality-gates.git")
                    }
                }
            }
        }
    }
}
