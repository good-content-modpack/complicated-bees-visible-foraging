import java.security.MessageDigest
import java.util.HexFormat
import java.util.UUID

plugins { id("net.minecraftforge.gradle") version "6.0.54" }
group = "com.goodcontent"
version = "0.1.0"
java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))
val nativeFixture by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
    runtimeClasspath += compileClasspath
}
val fixtureDir = layout.buildDirectory.dir("native/${UUID.randomUUID()}").get().asFile
minecraft {
    mappings("official", "1.20.1")
    jarJar.enable()
    runs.create("gameTestServer") {
        workingDirectory(fixtureDir)
        property("mixin.env.remapRefMap", "true")
        property("mixin.env.refMapRemappingFile", "${projectDir}/build/createSrgToMcp/output.srg")
        args("--mixin.config", "visible_foraging.mixins.json")
        property("forge.enableGameTest", "true")
        property("forge.gameTestServer", "true")
        property("forge.enabledGameTestNamespaces", "visible_foraging")
        mods.create("visible_foraging") { source(sourceSets.main.get()); source(nativeFixture) }
    }
}
repositories {
    maven("https://www.cursemaven.com") { content { includeGroup("curse.maven") } }
    mavenCentral()
}
val beeModule = "complicated-bees-1100137"
val beeFile = "8277762"
val beeDependency = "curse.maven:$beeModule:$beeFile"
val beeSha256 = "0c9810afbd0ea861062503081cc34c5615071d4e393190c062bfae22bb32a1f8"
val upstreamPin = configurations.create("upstreamBeePin") { isTransitive = false }
dependencies {
    add(upstreamPin.name, beeDependency)
    runtimeOnly(fg.deobf("curse.maven:patchouli-306770:7731017"))
    minecraft("net.minecraftforge:forge:1.20.1-47.4.22")
    implementation(fg.deobf(beeDependency))
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.4")
    val extras = implementation(jarJar("io.github.llamalad7:mixinextras-forge:0.5.4")!!)!!
    jarJar.ranged(extras, "[0.5.4,0.5.5)")
    testImplementation("io.github.llamalad7:mixinextras-common:0.5.4")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
}
tasks.withType<Jar>().configureEach { manifest.attributes("MixinConfigs" to "visible_foraging.mixins.json") }
tasks.withType<JavaCompile>().configureEach { options.compilerArgs.add("-proc:none") }
val checkBeeProviderPin by tasks.registering {
    inputs.files(upstreamPin)
    inputs.property("beeCoordinate",beeDependency)
    inputs.property("beeSha256",beeSha256)
    doLast {
        val raw = upstreamPin.resolvedConfiguration.resolvedArtifacts.single()
        val gav = raw.moduleVersion.id
        check("${gav.group}:${gav.name}:${gav.version}" == beeDependency && raw.classifier == null && raw.extension == "jar") {
            "Raw Complicated Bees ABI witness is not the pinned provider artifact"
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.file.readBytes())
        check(HexFormat.of().formatHex(digest) == beeSha256) { "Unexpected Complicated Bees provider digest" }
    }
}
tasks.test {
    dependsOn(checkBeeProviderPin)
    useJUnitPlatform()
    inputs.files(upstreamPin)
    doFirst { systemProperty("bc.colonyEmi.bees", upstreamPin.singleFile.absolutePath) }
}
tasks.named<Jar>("jar") { archiveClassifier.set("slim") }
tasks.named<Jar>("jarJar") { archiveClassifier.set(""); finalizedBy("reobfJarJar") }
tasks.register("stageRuntimeJar") { dependsOn("reobfJarJar") }
tasks.register("verifyFast") { dependsOn("check", "stageRuntimeJar", nativeFixture.classesTaskName) }
val prepareGameTestStructures by tasks.registering(Copy::class) {
    from("src/gameTest/structures")
    into(fixtureDir.resolve("gameteststructures"))
}
tasks.matching { it.name == "runGameTestServer" }.configureEach {
    dependsOn(prepareGameTestStructures, nativeFixture.classesTaskName, checkBeeProviderPin)
    doFirst {
        val mapped = configurations.runtimeClasspath.get().resolvedConfiguration.resolvedArtifacts.filter {
            it.moduleVersion.id.group == "curse.maven" && it.moduleVersion.id.name == beeModule
        }
        check(mapped.size == 1 && mapped.single().moduleVersion.id.version == "${beeFile}_mapped_official_1.20.1") {
            "Native Complicated Bees classpath is not the Forge-mapped reviewed provider"
        }
        file("run-gametest/eula.txt").copyTo(fixtureDir.resolve("eula.txt"))
        fixtureDir.resolve("server.properties").writeText("""
            server-ip=127.0.0.1
            server-port=0
            level-type=minecraft:flat
            generate-structures=false
            level-seed=0
            generator-settings={"layers":[{"block":"minecraft:bedrock","height":1},{"block":"minecraft:dirt","height":2},{"block":"minecraft:grass_block","height":1}],"biome":"minecraft:plains","lakes":false,"features":false,"structure_overrides":[]}
        """.trimIndent())
    }
    doLast {
        val log = fixtureDir.resolve("logs/latest.log").readText()
        check("All 3 required tests passed" in log && "/FATAL]" !in log && "/ERROR]" !in log) {
            "GameTest evidence missing or failure in $fixtureDir/logs/latest.log"
        }
    }
}
tasks.register("verifyFull") { dependsOn("verifyFast", "runGameTestServer") }
apply(from = "gradle/colony-contract.gradle.kts")
