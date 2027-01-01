plugins {
    java
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.24"
}

group = "com.mczinc"
version = "1.0.0"

java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(21))
}

paperweight.reobfArtifactConfiguration =
    io.papermc.paperweight.userdev.ReobfArtifactConfiguration.MOJANG_PRODUCTION

dependencies {
    // Purpur, Paper'ın üzerine kurulu olduğu için Paper geliştirme paketi Purpur'da çalışır.
    paperweight.paperDevBundle("1.21.11-R0.1-SNAPSHOT")
}

tasks {
    withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
        options.release.set(21)
    }
    processResources {
        filteringCharset = "UTF-8"
        val pluginVersion = project.version.toString()
        filesMatching("plugin.yml") {
            expand("version" to pluginVersion)
        }
    }
    jar {
        archiveFileName.set("MCZinc.jar")
        manifest {
            attributes["paperweight-mappings-namespace"] = "mojang"
        }
    }
}
