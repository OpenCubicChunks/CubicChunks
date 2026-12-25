import org.gradle.api.Action
import org.gradle.api.Project

pluginManagement {
    repositories {
        gradlePluginPortal()
        maven {
            name = "NeoForged"
            setUrl("https://maven.neoforged.net/releases")
        }
        maven {
            setUrl("https://repo.spongepowered.org/repository/maven-public/")
        }
        maven {
            name = "Garden of Fancy"
            setUrl("https://maven.gofancy.wtf/releases")
        }
    }
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "org.spongepowered.mixin") {
                useModule("org.spongepowered:mixingradle:${requested.version}")
            }
        }
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention").version("1.0.0")
}
rootProject.name = "CubicChunks"

// Plugins such as `idea` read project.version while being applied, before the
// build script body configures the mcGitVersion extension. Apply and configure
// it here so the version is available to every project plugin.
gradle.beforeProject(Action<Project> {
    pluginManager.apply("io.github.opencubicchunks.gradle.mcGitVersion")
    val mcGitVersion = extensions.getByName("mcGitVersion")
    mcGitVersion.javaClass.getMethod("setSnapshot", java.lang.Boolean.TYPE).invoke(mcGitVersion, true)
    mcGitVersion.javaClass.getMethod("setCommitVersion", String::class.java, String::class.java)
        .invoke(mcGitVersion, "tags/v0.0", "0.0")
})

includeBuild("CubicChunksAPI") {
    dependencySubstitution {
        substitute(module("io.github.opencubicchunks:cubicchunks-api")).using(project(":"))
    }
}