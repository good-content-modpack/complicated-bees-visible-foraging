import java.util.jar.Manifest
import java.util.zip.ZipFile
import org.objectweb.asm.Opcodes
import org.objectweb.asm.tree.*
buildscript {
    repositories { mavenCentral() }
    dependencies { classpath("org.ow2.asm:asm-tree:9.7.1") }
}
// Archive-only legacy contract: no class loading, reflection, game queries or production mutation.
fun checkLegacyAppearance(activity: ClassNode, helper: ClassNode?) {
    val owner = "com/goodcontent/visibleforaging/compat/bees/ColonyAppearance"
    val tag = "net/minecraft/nbt/CompoundTag"
    val legacy = "cross_mod_fixes:colony_active"
    check(helper != null && helper.name == owner) { "Missing actual colony appearance helper" }
    fun method(node: ClassNode, name: String, desc: String): MethodNode =
        checkNotNull(node.methods.singleOrNull { it.name == name && it.desc == desc }) { "Missing colony method $name$desc" }
    fun call(n: AbstractInsnNode, opcode: Int, target: String, name: String, desc: String): Boolean =
        n is MethodInsnNode && n.opcode == opcode && n.owner == target && n.name == name && n.desc == desc
    fun sequence(method: MethodNode, vararg predicates: (AbstractInsnNode) -> Boolean): Boolean {
        val code = method.instructions.toArray().filter { it.opcode >= 0 }
        return (0..(code.size - predicates.size)).any { offset -> predicates.indices.all { predicates[it](code[offset + it]) } }
    }
    fun aload(n: AbstractInsnNode, slot: Int) = n is VarInsnNode && n.opcode == Opcodes.ALOAD && n.`var` == slot
    fun key(n: AbstractInsnNode) = n is LdcInsnNode && n.cst == legacy
    val update = method(activity, "m_5995_", "()L$tag;")
    check(activity.methods.any { it.name == "m_58483_" }) { "Missing native BE packet override mapping" }
    val receive = method(activity, "handleUpdateTag", "(L$tag;)V")
    val packet = method(activity, "onDataPacket", "(Lnet/minecraft/network/Connection;Lnet/minecraft/network/protocol/game/ClientboundBlockEntityDataPacket;)V")
    check(update.instructions.toArray().count { call(it, Opcodes.INVOKEVIRTUAL, owner, "write", "(L$tag;)V") } == 1) { "BE update tag must invoke actual helper write once" }
    check(receive.instructions.toArray().count { call(it, Opcodes.INVOKESTATIC, owner, "read", "(L$tag;)L$owner;") } == 1) { "BE receive tag must invoke actual helper read once" }
    check(packet.instructions.toArray().any { call(it, Opcodes.INVOKEVIRTUAL, activity.name, "handleUpdateTag", "(L$tag;)V") }) { "BE packet must reach actual receive callback" }
    val write = method(helper, "write", "(L$tag;)V")
    check(sequence(write, { aload(it, 1) }, ::key, { aload(it, 0) },
        { it is FieldInsnNode && it.opcode == Opcodes.GETFIELD && it.owner == owner && it.name == "active" && it.desc == "Z" },
        { call(it, Opcodes.INVOKEVIRTUAL, tag, "m_128379_", "(Ljava/lang/String;Z)V") })) { "Same legacy key must serialize actual active boolean via native putBoolean" }
    val read = method(helper, "read", "(L$tag;)L$owner;")
    check(sequence(read, { aload(it, 0) }, ::key, { it.opcode == Opcodes.ICONST_1 },
        { call(it, Opcodes.INVOKEVIRTUAL, tag, "m_128425_", "(Ljava/lang/String;I)Z") })) { "Legacy read must validate native boolean BYTE type on same key" }
    // Existing strict reader uses getByte==1, preserving putBoolean's canonical0/1 behavior;
    // do not rewrite production to introduce getBoolean's broader noncanonical-nonzero acceptance.
    check(sequence(read, { aload(it, 0) }, ::key,
        { call(it, Opcodes.INVOKEVIRTUAL, tag, "m_128445_", "(Ljava/lang/String;)B") },
        { it.opcode == Opcodes.ICONST_1 }, { it is JumpInsnNode && it.opcode == Opcodes.IF_ICMPNE })) { "Legacy read must consume canonical boolean value, not a dummy key or filename" }
}

val verifyRuntimeColony by tasks.registering {
    group = "verification"
    dependsOn("stageRuntimeJar")
    doLast {
        ZipFile(layout.buildDirectory.file("libs/${project.name}-$version.jar").get().asFile).use { zip ->
            fun bytes(path: String) = zip.getInputStream(zip.getEntry(path)
                ?: throw GradleException("Missing colony/EMI runtime entry $path")).use { it.readBytes() }.toString(Charsets.ISO_8859_1)
            val configName = "visible_foraging.mixins.json"
            check(zip.getEntry("META-INF/MANIFEST.MF") != null) { "Missing runtime manifest" }
            val manifest = zip.getInputStream(zip.getEntry("META-INF/MANIFEST.MF")).use(::Manifest)
            check(manifest.mainAttributes.getValue("MixinConfigs")?.split(',')?.map(String::trim)?.contains(configName) == true) {
                "Runtime manifest does not activate visible foraging mixins"
            }
            val config = groovy.json.JsonSlurper().parseText(bytes(configName)) as Map<*, *>
            val common = config["mixins"] as? List<*>
            val expected = setOf("ColonyActivityMixin", "DecodedChromosomeColorMixin", "QueenColorInvalidationMixin", "ForageLogicMixin")
            check(config["required"] == true && config["package"] == "com.goodcontent.visibleforaging.mixin.complicatedbees"
                    && common != null && common.size == expected.size && common.toSet() == expected) { "Missing or different common colony mixin registration" }
            val root = "com/goodcontent/visibleforaging/"
            expected.forEach { bytes(root + "mixin/complicatedbees/$it.class") }
            val activity = bytes(root + "mixin/complicatedbees/ColonyActivityMixin.class")
            check(activity.contains("m_5995_") && activity.contains("m_58483_")
                && activity.contains("handleUpdateTag") && activity.contains("onDataPacket")
                && activity.contains("tickServer")) {
                "Cosmetic activity must retain production native BE update override mappings"
            }
            fun node(path: String): ClassNode = ClassNode().also {
                org.objectweb.asm.ClassReader(zip.getInputStream(zip.getEntry(path)
                    ?: throw GradleException("Missing colony runtime helper $path")).use { input -> input.readBytes() })
                    .accept(it, org.objectweb.asm.ClassReader.SKIP_DEBUG or org.objectweb.asm.ClassReader.SKIP_FRAMES)
            }
            checkLegacyAppearance(node(root + "mixin/complicatedbees/ColonyActivityMixin.class"),
                node(root + "compat/bees/ColonyAppearance.class"))
            val swarm = bytes(root + "client/bees/ColonySwarms.class")
            check(swarm.contains("FairColonyScan") && swarm.contains("ParticleStatus") && swarm.contains("MINIMAL"))
            bytes("assets/cross_mod_fixes/particles/colony_bee.json")
            check(zip.getEntry("assets/cross_mod_fixes/textures/particle/colony_bee.png") != null)
            check(zip.entries().asSequence().none {
                it.name.contains("ColonyActivityGameTests") || it.name.startsWith("gameteststructures/")
            }) { "Native colony fixtures must not ship" }
        }
    }
}
tasks.named("verifyFast") { dependsOn(verifyRuntimeColony) }
