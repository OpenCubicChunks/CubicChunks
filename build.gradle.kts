import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import io.github.opencubicchunks.gradle.GenerateVersionLog
import net.minecraftforge.gradle.userdev.tasks.RenameJarInPlace
import org.gradle.api.tasks.testing.Test
import java.nio.charset.StandardCharsets
import java.nio.file.FileSystems
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.*

plugins {
    java
    `maven-publish`
    signing
    idea
    id("net.minecraftforge.gradle").version("6.0.54")
    id("wtf.gofancy.fancygradle").version("1.1.3-0")
    id("org.spongepowered.mixin").version("0.7.38")
    id("com.gradleup.shadow").version("9.2.2")
    id("com.github.hierynomus.license").version("0.16.1")
    id("io.github.opencubicchunks.gradle.mcGitVersion")
    id("io.github.opencubicchunks.gradle.mixingen")
}

val licenseYear: String by project
val projectName: String by project
val doRelease: String by project
val theForgeVersion: String by project

logger.error(project.gradle.gradleVersion)
group = "io.github.opencubicchunks"

base {
    archivesName.set("CubicChunks")
}

mcGitVersion {
    isSnapshot = true
    setCommitVersion("tags/v0.0", "0.0")
}

java.toolchain.languageVersion.set(JavaLanguageVersion.of(8))

fancyGradle {
    patches {
        resources
        coremods
        codeChickenLib
        asm
        mergetool
    }
}

minecraft {
    mappings("stable", "39-1.12")

    val args = listOf(
            "-Dfml.coreMods.load=io.github.opencubicchunks.cubicchunks.core.asm.coremod.CubicChunksCoreMod", //the core mod class, needed for mixins
            "-Dmixin.env.compatLevel=JAVA_8", //needed to use java 8 when using mixins
            "-Dmixin.debug.verbose=true", //verbose mixin output for easier debugging of mixins
            "-Dmixin.debug.export=true", //export classes from mixin to runDirectory/.mixin.out
            "-Dcubicchunks.debug=true", //various debug options of cubic chunks mod. Adds items that are not normally there!
            "-XX:-OmitStackTraceInFastThrow", //without this sometimes you end up with exception with empty stacktrace
            "-Dmixin.checks.interfaces=true", //check if all interface methods are overriden in mixin
            "-Dfml.noGrab=false", //change to disable Minecraft taking control over mouse
            "-ea", //enable assertions
            "-da:io.netty..." //disable netty assertions because they sometimes fail
    )

    runs {
        create("client") {
            workingDirectory(project.file("run"))
            property("forge.logging.markers", "SCAN,REGISTRIES,REGISTRYDUMP")
            property("forge.logging.console.level", "debug")
            jvmArgs(args)
        }

        create("server") {
            workingDirectory(project.file("run"))
            property("forge.logging.markers", "SCAN,REGISTRIES,REGISTRYDUMP")
            property("forge.logging.console.level", "debug")
            jvmArgs(args)
        }
    }
}

sourceSets {
    create("optifine_dummy")
    // TODO: make this unnecessary, it's an awful hack
    create("api") {
        if (!System.getProperty("idea.sync.active", "false").toBoolean()) {
            java {
                srcDir("CubicChunksAPI/src/main/java")
            }
            resources {
                srcDir("CubicChunksAPI/src/main/resources")
            }
            compileClasspath = sourceSets.main.get().compileClasspath
        }
    }
}

val embed: Configuration by configurations.creating
val coreShadow: Configuration by configurations.creating

configurations {
    implementation {
        extendsFrom(embed)
        extendsFrom(coreShadow)
    }
}

repositories {
    mavenCentral()
    maven {
        setUrl("https://files.minecraftforge.net/maven/")
    }
    maven {
        setUrl("https://oss.sonatype.org/content/repositories/public/")
    }
    maven {
        setUrl("https://repo.spongepowered.org/maven")
    }
    maven {
        setUrl("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    }
}

dependencies {
    minecraft(group = "net.minecraftforge", name = "forge", version = theForgeVersion)

    compileOnly(sourceSets["optifine_dummy"].output)

    compileOnly("org.spigotmc:spigot-api:1.12.2-R0.1-SNAPSHOT") // Spigot API - used for Bukkit sided mixins
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.hamcrest:hamcrest-junit:2.0.0.0")
    testImplementation("it.ozimov:java7-hamcrest-matchers:1.3.0")
    testImplementation("org.mockito:mockito-core:4.2.0")
    testImplementation("org.spongepowered:launchwrappertestsuite:1.0-SNAPSHOT")

    coreShadow("org.spongepowered:mixin:0.8.1-SNAPSHOT") {
        isTransitive = false
    }

    embed("io.github.opencubicchunks:regionlib:0.78.0-SNAPSHOT")
    implementation("io.github.opencubicchunks:cubicchunks-api:1.12.2-0.0-SNAPSHOT")
    if (!System.getProperty("idea.sync.active", "false").toBoolean()) {
        annotationProcessor("org.spongepowered:mixin:0.8.4:processor")
    }
}

idea {
    module.apply {
        inheritOutputDirs = true
    }
    module.isDownloadJavadoc = true
    module.isDownloadSources = true
}

mixin {
    val forgeMinorVersion = theForgeVersion.split(Regex("-")).getOrNull(1)?.split(Regex("\\."))?.getOrNull(1)
            ?: throw IllegalStateException("Couldn't parse forge version")
    token("MC_FORGE", forgeMinorVersion)
}

sourceSets.main {
    ext["refMap"] = "cubicchunks.mixins.refmap.json"
}

mixinGen {
    filePattern = "cubicchunks.mixins.%s.json"
    defaultRefmap = "cubicchunks.mixins.refmap.json"
    defaultPackagePrefix = "io.github.opencubicchunks.cubicchunks.core.asm.mixin"
    defaultCompatibilityLevel = "JAVA_8"
    defaultMinVersion = "0.7.10"

    config("core_sided.bukkit") {
        required = false
        conformVisibility = true
    }
    config("core_sided.vanilla") {
        required = false
        conformVisibility = true
    }
    config("core") {
        required = true
        conformVisibility = true
        injectorsDefaultRequire = 1
    }
    config("fixes") {
        required = false
        conformVisibility = true
    }
    config("noncritical") {
        required = false
        conformVisibility = true
    }
    config("selectable") {
        required = true
        conformVisibility = true
        injectorsDefaultRequire = 1
        configurationPlugin = "io.github.opencubicchunks.cubicchunks.core.asm.CubicChunksMixinConfig"
    }
}

tasks {
    fun Test.configureMixinTest(tweakerClass: String, runDirectoryName: String, countInjections: Boolean) {
        dependsOn("createSrgToMcp")
        val srgFile = layout.buildDirectory.file("createSrgToMcp/output.srg").get().asFile
        val generatedRefmapDir = layout.buildDirectory.dir("tmp/compileJava")
        val testRunDir = layout.buildDirectory.dir(runDirectoryName)
        testClassesDirs = sourceSets.test.get().output.classesDirs
        classpath = sourceSets.test.get().runtimeClasspath + files(generatedRefmapDir)
        workingDir = testRunDir.get().asFile
        doFirst {
            testRunDir.get().asFile.mkdirs()
        }
        systemProperty("lwts.tweaker", tweakerClass)
        systemProperty("mixin.env.refMapRemappingFile", srgFile.absolutePath)
        systemProperty("net.minecraftforge.gradle.GradleStart.srg.srg-mcp", srgFile.absolutePath)
        systemProperty("mixin.env.remapRefMap", "true")
        systemProperty("mixin.env.compatLevel", "JAVA_8")
        systemProperty("mixin.debug.verbose", "true") //verbose mixin output for easier debugging of mixins
        systemProperty("mixin.debug.countInjections", countInjections.toString()) //fail when injection point is not found
        systemProperty("mixin.checks.interfaces", "true") //check if all interface methods are overriden in mixin
        testLogging {
            showStandardStreams = true
        }
    }

    test {
        configureMixinTest("io.github.opencubicchunks.cubicchunks.tweaker.MixinTweakerServer", "test-run/server", true)
    }

    val testClient = register<Test>("testClient") {
        group = "verification"
        description = "Runs tests with Mixin configured for the client side"
        configureMixinTest("io.github.opencubicchunks.cubicchunks.tweaker.MixinTweakerClient", "test-run/client", true)
    }

    test {
        dependsOn(testClient)
    }

    fun substituteVersion(jar: Jar) {
        val fs = FileSystems.newFileSystem(jar.archiveFile.get().asFile.toPath(), jar.javaClass.classLoader)
        var str = String(Files.readAllBytes(fs.getPath("mcmod.info")), StandardCharsets.UTF_8)
        str = str.replace("%%VERSION%%", project.version.toString())
        Files.write(fs.getPath("mcmod.info"), str.toByteArray(StandardCharsets.UTF_8), StandardOpenOption.TRUNCATE_EXISTING)
        fs.close()
    }

    fun configureManifest(manifest: Manifest) {
        manifest.attributes(
                "Specification-Title" to project.name,
                "Specification-Version" to project.version,
                "Specification-Vendor" to "OpenCubicChunks",
                "Implementation-Title" to "${project.group}.${project.name.lowercase(Locale.ROOT).replace(' ', '_')}",
                "Implementation-Version" to project.version,
                "Implementation-Vendor" to "OpenCubicChunks",
                "Implementation-Timestamp" to DateTimeFormatter.ISO_INSTANT.format(Instant.now()),
                "FMLCorePlugin" to "io.github.opencubicchunks.cubicchunks.core.asm.coremod.CubicChunksCoreMod",
                "TweakClass" to "org.spongepowered.asm.launch.MixinTweaker",
                "TweakOrder" to "0",
                "ForceLoadAsMod" to "true",
                "FMLCorePluginContainsFMLMod" to "true" // workaround for mixin double-loading the mod on new forge versions
        )
    }

    fun configureShadowJar(task: ShadowJar, classifier: String) {
        task.configurations.set(listOf(coreShadow, embed))
        task.exclude("META-INF/MUMFREY*")
        task.from(sourceSets["main"].output)
        task.from(sourceSets["api"].output)
        task.exclude("log4j2.xml")
        task.into("/") {
            from(embed)
        }
        task.archiveClassifier.set(classifier)
        configureManifest(task.manifest)
    }

    //afterEvaluate {
    //    getByName("reobfJar").enabled = false;
    //}

    jar {
        from(sourceSets["main"].output)
        from(sourceSets["api"].output)
        exclude("LICENSE.txt", "log4j2.xml")
        configureManifest(manifest)
        archiveClassifier.set("dev")
        doLast {
            substituteVersion(this as Jar)
        }
    }

    compileJava {
        options.isDeprecation = true
        options.compilerArgs.add("-Xlint:unchecked")
    }

    javadoc {
        source(sourceSets.main.get().allJava, sourceSets["api"].allJava)
        (options as StandardJavadocDocletOptions).tags = listOf("reason")
    }

    val deobfSourcesJar by creating(Jar::class) {
        archiveClassifier.set("sources")
        from(sourceSets["main"].java.srcDirs)
        from(sourceSets["api"].java.srcDirs)
    }

    val devShadowJar by creating(ShadowJar::class) {
        configureShadowJar(this, "dev-all")
        doLast {
            substituteVersion(this as Jar)
        }
    }

    val deobfApiJar by creating(Jar::class) {
        archiveClassifier.set("api-dev")
        from(sourceSets["api"].output)
    }

    val deobfApiSrcJar by creating(Jar::class) {
        archiveClassifier.set("api-sources")
        from(sourceSets["api"].java.srcDirs)
    }

    val javadocApi by creating(Javadoc::class) {
        source = sourceSets["api"].allJava
        doFirst {
            classpath = configurations.compileClasspath.get()
        }
    }

    // gradle complains about using output of javadocApi in javadocJar and javadoc in javadocApiJar when not specifying dependencies on them
    // I don't know why
    val javadocJar by creating(Jar::class) {
        dependsOn(javadoc, javadocApi)
        archiveClassifier.set("javadoc")
        from(javadoc)
    }

    val javadocApiJar by creating(Jar::class) {
        dependsOn(javadocApi, javadoc)
        archiveClassifier.set("api-javadoc")
        from(javadocApi)
    }

    val apiJar by creating(Jar::class) {
        archiveClassifier.set("api")
        from(sourceSets["api"].output)
    }

    shadowJar {
        configureShadowJar(this, "all")
        doLast {
            substituteVersion(this as Jar)
        }
    }

    reobf {
        create("apiJar")
        create("shadowJar")
    }

    apiJar.finalizedBy("reobfApiJar")

    shadowJar {
        finalizedBy("reobfShadowJar")
    }

    val generateBuildVersionLog by registering( GenerateVersionLog::class) { ->
        outputFile.set(
            layout.buildDirectory.file("libs/CubicChunks-$version-version-log.txt")
        )
        outputs.upToDateWhen { false }
    }

    build {
        dependsOn(apiJar, deobfApiJar, deobfApiSrcJar, javadocApiJar,
                shadowJar, devShadowJar, javadocJar, deobfSourcesJar, generateBuildVersionLog)
    }

    afterEvaluate {
        getByName("configureReobfTaskForReobfShadowJar").mustRunAfter("compileJava")
    }

    publish {
        dependsOn(gradle.includedBuild("CubicChunksAPI").task(":publish"))
    }
}

configurations {
    create("mainArchives")
    create("apiArchives")
}

// tasks must be before artifacts, don't change the order
artifacts {
    archives(tasks["shadowJar"])
    add("mainArchives", tasks["devShadowJar"])
    add("mainArchives", tasks["deobfSourcesJar"])
    add("mainArchives", tasks["javadocJar"])

    add("apiArchives", tasks["deobfApiSrcJar"])
    add("apiArchives", tasks["apiJar"])
    add("apiArchives", tasks["javadocApiJar"])
    add("apiArchives", tasks["deobfApiJar"])
}

publishing {
    repositories {
        //only register maven.daporkchop.net repository if these environment variables are set
        val ossrhMavenUsername = (project.properties["OSSRH_USERNAME"] ?: System.getenv("OSSRH_USERNAME")) as String?
        val ossrhMavenPassword = (project.properties["OSSRH_PASSWORD"] ?: System.getenv("OSSRH_PASSWORD")) as String?
        maven {
            name = "main"

            val local = ossrhMavenUsername == null || ossrhMavenPassword == null
            if (local) {
                logger.warn("Username or password not set, publishing to local repository in build/mvnrepo/")
            }
            val localUrl = "$buildDir/mvnrepo"
            val releasesRepoUrl = "https://ossrh-staging-api.central.sonatype.com/service/local/staging/deploy/maven2/"
            //NOTE:
            //
            //Consuming Via Gradle⚓︎
            //
            //Configure your build.gradle file with the following:
            //
            //repositories {
            //  maven {
            //    name = 'Central Portal Snapshots'
            //    url = 'https://central.sonatype.com/repository/maven-snapshots/'
            //
            //    // Only search this repository for the specific dependency
            //    content {
            //      includeModule("<the snapshot's groupId>", "<the snapshot's artifactId>")
            //    }
            //  }
            //  mavenCentral()
            //}
            val snapshotsRepoUrl = "https://central.sonatype.com/repository/maven-snapshots/"

            setUrl(if (local) localUrl else if (doRelease.toBoolean()) releasesRepoUrl else snapshotsRepoUrl)
            if (!local) {
                credentials {
                    username = ossrhMavenUsername
                    password = ossrhMavenPassword
                }
            }
        }

        //only register maven.daporkchop.net repository if these environment variables are set
        val daporkchopMavenUsername = (project.properties["daporkchopMavenUsername"] ?: System.getenv("daporkchopMavenUsername")) as String?
        val daporkchopMavenPassword = (project.properties["daporkchopMavenPassword"] ?: System.getenv("daporkchopMavenPassword")) as String?
        if (daporkchopMavenUsername != null && daporkchopMavenPassword != null) {
            maven {
                name = "DaPorkchop_"

                val releasesRepoUrl = "https://maven.daporkchop.net/release/"
                val snapshotsRepoUrl = "https://maven.daporkchop.net/snapshot/"

                setUrl(if (doRelease.toBoolean()) releasesRepoUrl else snapshotsRepoUrl)
                credentials {
                    username = daporkchopMavenUsername
                    password = daporkchopMavenPassword
                }
            }
        }
    }
    publications {
        fun configureArtifacts(publication: MavenPublication) {
            publication.artifact(tasks["shadowJar"]) {
                classifier = ""
            }
            publication.artifact(tasks["devShadowJar"]) {
                classifier = "dev"
            }
            publication.artifact(tasks["deobfSourcesJar"]) {
                classifier = "sources"
            }
            publication.artifact(tasks["javadocJar"]) {
                classifier = "javadoc"
            }
        }

        fun configurePom(publication: MavenPublication) {
            publication.pom {
                name.set(projectName)
                description.set("Unlimited world height mod for Minecraft")
                packaging = "jar"
                url.set("https://github.com/OpenCubicChunks/CubicChunks")
                scm {
                    connection.set("scm:git:git://github.com/OpenCubicChunks/CubicChunks.git")
                    developerConnection.set("scm:git:ssh://git@github.com:OpenCubicChunks/CubicChunks.git")
                    url.set("https://github.com/OpenCubicChunks/CubicChunks")
                }

                licenses {
                    license {
                        name.set("The MIT License")
                        url.set("http://www.tldrlegal.com/license/mit-license")
                        distribution.set("repo")
                    }
                }

                developers {
                    developer {
                        id.set("Barteks2x")
                        name.set("Barteks2x")
                    }
                    // TODO: add more developers
                }

                issueManagement {
                    system.set("github")
                    url.set("https://github.com/OpenCubicChunks/CubicChunks/issues")
                }
            }
        }

        create<MavenPublication>("mod") {
            version = project.ext["mavenProjectVersion"]!!.toString()
            artifactId = "cubicchunks"

            configureArtifacts(this)
            configurePom(this)
        }

        //same as "mod", but using the full project version from mcGitVersion instead of mavenProjectVersion.
        create<MavenPublication>("versionedMod") {
            version = project.version.toString()
            artifactId = "cubicchunks"

            configureArtifacts(this)
            configurePom(this)
        }
    }

    //all publish tasks should depend on all of the tasks which generate the artifacts being published
    tasks.withType<AbstractPublishToMaven>().configureEach {
        dependsOn("shadowJar", "devShadowJar", "deobfSourcesJar", "javadocJar")
    }

    //this is kinda gross, but is apparently the recommended way to conditionally publish specific publications to specific repositories:
    //  see https://docs.gradle.org/current/userguide/publishing_customization.html#sec:publishing_maven:conditional_publishing
    tasks.withType<PublishToMavenRepository>().configureEach {
        val predicate = provider {
            (publication == publications["mod"] && repository == repositories.findByName("main")) ||
            (publication == publications["versionedMod"] && repository == repositories.findByName("DaPorkchop_"))
        }
        onlyIf("publishing mod to Sonatype repository, and versioned mod to DaPorkchop_ repository") {
            predicate.get()
        }
    }
}

signing {
    isRequired = false
    // isRequired = gradle.taskGraph.hasTask("uploadArchives")
    sign(configurations.archives.get())
}

license {
    ext["project"] = projectName
    ext["year"] = licenseYear
    exclude("**/*.info")
    exclude("**/package-info.java")
    exclude("**/*.json")
    exclude("**/*.xml")
    exclude("assets/*")
    exclude("io/github/opencubicchunks/cubicchunks/core/server/chunkio/async/forge/*") // Taken from forge
    exclude("io/github/opencubicchunks/cubicchunks/core/lighting/phosphor/*") // Taken from Phosphor
    exclude("net/optifine/**/*")
    header = file("HEADER.txt")
    ignoreFailures = false
    strictCheck = true
    mapping(mapOf("java" to "SLASHSTAR_STYLE"))
}