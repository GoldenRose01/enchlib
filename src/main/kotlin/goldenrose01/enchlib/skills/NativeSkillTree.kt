package goldenrose01.enchlib.skills

import goldenrose01.enchlib.network.OpenTreePayload
import goldenrose01.enchlib.network.TreeSyncPayload
import goldenrose01.enchlib.network.TreeUnlockPayload
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import goldenrose01.enchlib.skills.SkillTreeLayoutConfig.SkillNodeSpec
import goldenrose01.enchlib.skills.SkillTreeLayoutConfig.TreeLayout
import net.fabricmc.fabric.api.event.player.UseBlockCallback
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionResult
import kotlin.math.min

/**
 * EnchLib's own skill tree. It replaces the former Pufferfish's Skills integration:
 * the server keeps the unlocked nodes per player, validates every unlock request and
 * sends the unlocked ids to the client, which draws the tree in [SkillTreeScreen].
 *
 * Rules (same as the former integration):
 * - each tab (Armi, Strumenti, Armature, Archi) opens when its gate node in Generale is unlocked;
 * - the Altare di Fusione tab opens when a player uses the fusion altar;
 * - a node can be unlocked only when a neighbour is unlocked and its trial is complete;
 * - a milestone node in Generale unlocks when its tab has enough unlocked skills.
 */
object NativeSkillTree {
    const val GENERAL = "general"
    const val FUSION_ALTAR = "fusion_altar"
    const val ROOT_PREFIX = "root_"
    const val TAB_GATE_PREFIX = "unlock_tab_"
    private const val FUSION_ALTAR_BLOCK = "eldrich-surge:fusion_altar"

    private class Index(
        val nodes: Map<String, SkillNodeSpec>,
        val neighbours: Map<String, Set<String>>
    )

    @Volatile
    private var indexCache: Pair<TreeLayout, Index>? = null

    /** Layout-derived lookup tables, rebuilt only when the layout object changes. */
    private fun index(): Index {
        val layout = SkillTreeLayoutConfig.currentLayout
        indexCache?.let { (cachedLayout, cachedIndex) -> if (cachedLayout === layout) return cachedIndex }
        val neighbours = HashMap<String, MutableSet<String>>()
        fun link(a: String, b: String) {
            neighbours.getOrPut(a) { mutableSetOf() }.add(b)
            neighbours.getOrPut(b) { mutableSetOf() }.add(a)
        }
        for (node in layout.nodes) {
            node.parents.forEach { link(node.id, it) }
            node.bridges.forEach { link(node.id, it) }
        }
        val index = Index(layout.nodes.associateBy { it.id }, neighbours)
        indexCache = layout to index
        return index
    }

    /** Whether a tab is open for a set of unlocked node ids (server or client copy). */
    fun isCategoryUnlocked(unlocked: Set<String>, categoryId: String): Boolean {
        if (categoryId == GENERAL) return true
        val category = SkillTreeLayoutConfig.currentLayout.categories.firstOrNull { it.id == categoryId }
        if (category?.unlockedByDefault == true) return true
        return unlocked.contains(TAB_GATE_PREFIX + categoryId)
    }

    /** Whether a node is unlocked; root nodes are unlocked as soon as their tab is open. */
    fun isNodeUnlocked(unlocked: Set<String>, nodeId: String): Boolean {
        if (nodeId.startsWith(ROOT_PREFIX)) {
            return isCategoryUnlocked(unlocked, nodeId.removePrefix(ROOT_PREFIX))
        }
        return unlocked.contains(nodeId)
    }

    /** A node can be unlocked when its tab is open and one neighbour is unlocked. */
    fun isAvailable(unlocked: Set<String>, nodeId: String): Boolean {
        val index = index()
        val node = index.nodes[nodeId] ?: return false
        if (!isCategoryUnlocked(unlocked, node.category)) return false
        val neighbours = index.neighbours[nodeId].orEmpty()
        if (neighbours.isEmpty()) return true
        return neighbours.any { isNodeUnlocked(unlocked, it) }
    }

    fun countUnlockedIn(unlocked: Set<String>, categoryId: String): Int {
        val nodes = index().nodes
        return unlocked.count { id -> !id.startsWith(ROOT_PREFIX) && nodes[id]?.category == categoryId }
    }

    // ---- Server side ---------------------------------------------------------

    fun register() {
        PayloadTypeRegistry.serverboundPlay().register(TreeUnlockPayload.TYPE, TreeUnlockPayload.CODEC)
        PayloadTypeRegistry.clientboundPlay().register(TreeSyncPayload.TYPE, TreeSyncPayload.CODEC)
        PayloadTypeRegistry.clientboundPlay().register(OpenTreePayload.TYPE, OpenTreePayload.CODEC)

        ServerPlayNetworking.registerGlobalReceiver(TreeUnlockPayload.TYPE) { payload, context ->
            context.server().execute {
                tryUnlock(context.player(), payload.nodeId)
            }
        }

        UseBlockCallback.EVENT.register { player, world, _, hitResult ->
            if (!world.isClientSide && player is ServerPlayer) {
                val blockId = BuiltInRegistries.BLOCK.getKey(world.getBlockState(hitResult.blockPos).block)
                if (blockId.toString() == FUSION_ALTAR_BLOCK) {
                    unlockFusionAltar(player)
                }
            }
            InteractionResult.PASS
        }
    }

    fun onPlayerJoin(player: ServerPlayer) {
        autoUnlock(player)
        sendSync(player)
    }

    fun tickPlayer(player: ServerPlayer) {
        autoUnlock(player)
    }

    fun openFor(player: ServerPlayer) {
        if (ServerPlayNetworking.canSend(player, OpenTreePayload.TYPE)) {
            ServerPlayNetworking.send(player, OpenTreePayload)
        }
    }

    fun sendSync(player: ServerPlayer) {
        if (!ServerPlayNetworking.canSend(player, TreeSyncPayload.TYPE)) return
        val unlocked = PlayerEnchantmentProgression.unlockedNodes(player)
        ServerPlayNetworking.send(player, TreeSyncPayload(unlocked.joinToString("\n")))
    }

    fun unlockFusionAltar(player: ServerPlayer) {
        val unlocked = PlayerEnchantmentProgression.unlockedNodes(player)
        if (isCategoryUnlocked(unlocked, FUSION_ALTAR)) return
        PlayerEnchantmentProgression.unlockNode(player, TAB_GATE_PREFIX + FUSION_ALTAR)
        player.sendSystemMessage(Component.literal("✦ Tab 'Altare di Fusione' sbloccato!"))
        sendSync(player)
    }

    /** Client request: tries to unlock [nodeId]; the server re-checks every rule. */
    fun tryUnlock(player: ServerPlayer, nodeId: String): Boolean {
        val node = index().nodes[nodeId] ?: return false
        val unlocked = PlayerEnchantmentProgression.unlockedNodes(player)
        if (isNodeUnlocked(unlocked, nodeId)) return false
        if (!isAvailable(unlocked, nodeId)) {
            player.sendSystemMessage(Component.literal("✖ '${node.title}' non è ancora raggiungibile."))
            return false
        }

        val snapshot = EnchantmentObjectivesConfig.PlayerSnapshot.capture(player)
        when (val decision = SkillUnlockRules.decide(
            categoryPath = node.category,
            skillId = nodeId,
            countUnlockedIn = { path -> countUnlockedIn(unlocked, path) },
            threshold = SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD,
            isObjectiveCompleted = { EnchantmentObjectivesConfig.isCompleted(player, nodeId, snapshot) }
        )) {
            is SkillUnlockRules.Decision.RevertMilestone -> {
                player.sendSystemMessage(
                    Component.literal(
                        "✖ ${decision.link.milestoneTitle} bloccata:\n• Prova: Sblocca skill in '${decision.link.displayName}' (${decision.unlockedCount}/${decision.threshold})"
                    )
                )
                return false
            }
            SkillUnlockRules.Decision.RevertObjective -> {
                val progress = EnchantmentObjectivesConfig.describeProgress(player, nodeId)
                player.sendSystemMessage(Component.literal("✖ Prova incompleta per '${node.title}':\n$progress"))
                return false
            }
            SkillUnlockRules.Decision.Allow -> Unit
        }

        grant(player, node)
        autoUnlock(player)
        sendSync(player)
        return true
    }

    /** Unlocks every node whose trial is complete, repeating while new unlocks open more nodes. */
    fun autoUnlock(player: ServerPlayer) {
        val nodes = index().nodes.values
        val snapshot = EnchantmentObjectivesConfig.PlayerSnapshot.capture(player)
        var changed = true
        var passes = 0
        while (changed && passes < 4) {
            changed = false
            passes++
            for (node in nodes) {
                if (node.id.startsWith(ROOT_PREFIX)) continue
                if (SkillUnlockRules.milestoneLinkFor(node.id) != null) continue
                val unlocked = PlayerEnchantmentProgression.unlockedNodes(player)
                if (isNodeUnlocked(unlocked, node.id)) continue
                if (!isAvailable(unlocked, node.id)) continue
                if (!EnchantmentObjectivesConfig.isCompleted(player, node.id, snapshot)) continue
                grant(player, node)
                changed = true
            }
        }
        sendSync(player)
    }

    private fun grant(player: ServerPlayer, node: SkillNodeSpec) {
        PlayerEnchantmentProgression.unlockNode(player, node.id)
        node.enchantmentId?.takeIf { it.isNotBlank() }?.let { enchantmentId ->
            val current = PlayerEnchantmentProgression.getUnlockedLevel(player, enchantmentId)
            PlayerEnchantmentProgression.setUnlockedLevel(player, enchantmentId, min(node.maxLevel, maxOf(current, 1)))
        }

        if (node.id.startsWith(TAB_GATE_PREFIX)) {
            val tab = SkillUnlockRules.TAB_LINKS.firstOrNull { it.unlockGateId == node.id }
            player.sendSystemMessage(Component.literal("✦ Tab '${tab?.displayName ?: node.title}' sbloccato!"))
        } else if (SkillUnlockRules.milestoneLinkFor(node.id) == null) {
            player.sendSystemMessage(Component.literal("✔ Prova superata! Skill sbloccata: ${node.title}"))
        }

        checkMilestone(player, node.category)
    }

    private fun checkMilestone(player: ServerPlayer, categoryId: String) {
        val link = SkillUnlockRules.TAB_LINKS.firstOrNull { it.categoryPath == categoryId } ?: return
        val unlocked = PlayerEnchantmentProgression.unlockedNodes(player)
        if (!unlocked.contains(link.unlockGateId) || unlocked.contains(link.milestoneGateId)) return
        val count = countUnlockedIn(unlocked, categoryId)
        if (count < SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD) return
        PlayerEnchantmentProgression.unlockNode(player, link.milestoneGateId)
        player.sendSystemMessage(
            Component.literal(
                "★ ${link.milestoneTitle} sbloccata in Generale! (${link.displayName}: $count/${SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD} skill)"
            )
        )
    }

    // ---- Client side ---------------------------------------------------------

    @Volatile
    var clientUnlocked: Set<String> = emptySet()
        private set

    fun applyClientSync(payload: TreeSyncPayload) {
        clientUnlocked = payload.unlockedJoined.lineSequence().filter { it.isNotBlank() }.toSet()
    }

    fun clearClientSync() {
        clientUnlocked = emptySet()
    }
}
