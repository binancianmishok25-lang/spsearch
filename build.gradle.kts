plugins {
    alias(libs.plugins.fabric.loom)
}

base {
    archivesName = providers.gradleProperty("archives_base_name").get()
    version = libs.versions.mod.version.get()
    group = providers.gradleProperty("maven_group").get()
}

repositories {
    maven {
        name = "meteor-releases"
        url = uri("https://maven.meteordev.org/releases")
    }
    maven {
        name = "meteor-snapshots"
        url = uri("https://maven.meteordev.org/snapshots")
    }
}

dependencies {
    minecraft(libs.minecraft)
    add("mappings", loom.officialMojangMappings())
    add("modImplementation", libs.fabric.loader)
    add("modImplementation", libs.meteor.client)
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks {
    processResources {
        val properties = mapOf(
            "version" to project.version,
            "jdk_version" to libs.versions.jdk.get()
        )
        inputs.properties(properties)
        filesMatching("fabric.mod.json") { expand(properties) }
    }

    jar {
        from("LICENSE") {
            rename { "${it}_${base.archivesName.get()}" }
        }
    }

    withType<JavaCompile>().configureEach {
        options.release.set(21)
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
    }
}
