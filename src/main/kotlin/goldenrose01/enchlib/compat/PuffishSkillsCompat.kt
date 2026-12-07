package goldenrose01.enchlib.compat

import goldenrose01.enchlib.Enchlib
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import goldenrose01.enchlib.skills.EnchantmentObjectivesConfig
import goldenrose01.enchlib.skills.SkillTreeLayoutConfig
import goldenrose01.enchlib.utils.EnchLogger
import net.fabricmc.fabric.api.event.player.UseBlockCallback
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.InteractionResult
import net.puffish.skillsmod.api.Skill
import net.puffish.skillsmod.api.SkillsAPI
import net.puffish.skillsmod.api.experience.source.ExperienceSource
import net.puffish.skillsmod.api.experience.source.ExperienceSourceConfigContext
import net.puffish.skillsmod.api.experience.source.ExperienceSourceDisposeContext
import net.puffish.skillsmod.api.experience.source.ExperienceSourceFactory
import net.puffish.skillsmod.api.reward.Reward
import net.puffish.skillsmod.api.reward.RewardConfigContext
import net.puffish.skillsmod.api.reward.RewardDisposeContext
import net.puffish.skillsmod.api.reward.RewardFactory
import net.puffish.skillsmod.api.reward.RewardUpdateContext
import net.puffish.skillsmod.api.util.Problem
import net.puffish.skillsmod.api.util.Result
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

object PuffishSkillsCompat {
    private val GENERAL_CATEGORY_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "general")
    private val WEAPONS_CATEGORY_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "weapons")
    private val ARMOR_CATEGORY_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "armor")
    private val BOWS_CATEGORY_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "bows")
    private val TOOLS_CATEGORY_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "tools")
    private val FUSION_ALTAR_CATEGORY_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "fusion_altar")

    private val CATEGORY_PATHS = setOf("general", "weapons", "armor", "bows", "tools", "fusion_altar")

    private data class TabLink(
        val categoryId: Identifier,
        val displayName: String,
        val unlockGateId: String,
        val milestoneGateId: String,
        val milestoneTitle: String
    )

    private val TAB_LINKS = listOf(
        TabLink(WEAPONS_CATEGORY_ID, "Armi", "unlock_tab_weapons", "milestone_weapons", "Sintonia Bellica"),
        TabLink(TOOLS_CATEGORY_ID, "Strumenti & Pesca", "unlock_tab_tools", "milestone_tools", "Sintonia Mineraria"),
        TabLink(ARMOR_CATEGORY_ID, "Armature", "unlock_tab_armor", "milestone_armor", "Sintonia Difensiva"),
        TabLink(BOWS_CATEGORY_ID, "Archi & Balestre", "unlock_tab_bows", "milestone_bows", "Sintonia Balistica")
    )

    private val LINK_BY_UNLOCK_GATE = TAB_LINKS.associateBy { it.unlockGateId }
    private val LINK_BY_MILESTONE_GATE = TAB_LINKS.associateBy { it.milestoneGateId }
    private val LINK_BY_CATEGORY = TAB_LINKS.associateBy { it.categoryId }

    private val REWARD_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "unlock_enchantment")
    private val SOURCE_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "enchantment_usage")

    @Volatile
    private var initialized = false

    fun isAvailable(): Boolean =
        FabricLoader.getInstance().isModLoaded("puffish_skills") &&
            EnchLibOverhaulConfig.get().skillTree.puffishIntegrationEnabled

    fun register() {
        if (!FabricLoader.getInstance().isModLoaded("puffish_skills")) return
        runCatching {
            PuffishBridge.registerInternal()
            UseBlockCallback.EVENT.register { player, world, _, hitResult ->
                if (!world.isClientSide && player is ServerPlayer) {
                    val blockId = BuiltInRegistries.BLOCK.getKey(world.getBlockState(hitResult.blockPos).block)
                    if (blockId.toString() == "eldrich-surge:fusion_altar") {
                        unlockFusionAltarTab(player)
                    }
                }
                InteractionResult.PASS
            }
            initialized = true
            EnchLogger.info("Integrazione Pufferfish's Skills (Multi-Tab) registrata con successo.")
        }.onFailure {
            EnchLogger.warn("Impossibile registrare integrazione Pufferfish's Skills: ${it.message}")
        }
    }

    fun unlockFusionAltarTab(player: ServerPlayer) {
        if (!initialized || !isAvailable()) return
        runCatching { PuffishBridge.unlockCategory(player, FUSION_ALTAR_CATEGORY_ID, "Altare di Fusione") }
    }

    fun awardUsageExperience(player: ServerPlayer, amount: Int) {
        if (!initialized || !isAvailable() || amount <= 0) return
        runCatching { PuffishBridge.awardXp(player, amount) }
    }

    fun awardSkillPoints(player: ServerPlayer, points: Int) {
        if (!initialized || !isAvailable() || points <= 0) return
        runCatching { PuffishBridge.awardPoints(player, points) }
    }

    fun onPlayerJoin(player: ServerPlayer) {
        if (!initialized || !isAvailable()) return
        runCatching { PuffishBridge.syncPlayerCategoriesAndMilestones(player) }
    }

    private object PuffishBridge {
        private val revertingPlayers = ConcurrentHashMap.newKeySet<UUID>()

        private class UsageExperienceSource : ExperienceSource {
            override fun dispose(context: ExperienceSourceDisposeContext) {}
        }

        private class UnlockEnchantmentReward(
            private val enchantmentId: String,
            private val maxLevel: Int
        ) : Reward {
            override fun update(context: RewardUpdateContext) {
                val player = context.player
                if (revertingPlayers.contains(player.uuid)) return
                val level = context.count.coerceIn(0, maxLevel)
                PlayerEnchantmentProgression.setUnlockedLevel(player, enchantmentId, level)
            }

            override fun dispose(context: RewardDisposeContext) {}
        }

        fun registerInternal() {
            SkillsAPI.registerReward(REWARD_ID, object : RewardFactory {
                override fun create(context: RewardConfigContext): Result<out Reward, Problem> {
                    val dataResult = context.data.andThen { it.asObject }
                    val obj = dataResult.success.orElse(null)
                        ?: return Result.failure(Problem.message("Expected object for enchlib:unlock_enchantment"))
                    val enchId = obj.getString("enchantment").success.orElse(null)
                        ?: return Result.failure(Problem.message("Missing 'enchantment' string"))
                    val maxLvl = obj.getInt("max_level").success.orElse(5)
                    return Result.success(UnlockEnchantmentReward(enchId, maxLvl))
                }
            })

            SkillsAPI.registerExperienceSource(SOURCE_ID, object : ExperienceSourceFactory {
                override fun create(context: ExperienceSourceConfigContext): Result<out ExperienceSource, Problem> =
                    Result.success(UsageExperienceSource())
            })

            SkillsAPI.registerSkillUnlockEvent { player, categoryId, skillId ->
                if (categoryId.namespace != Enchlib.MOD_ID || categoryId.path !in CATEGORY_PATHS) return@registerSkillUnlockEvent
                if (skillId.startsWith("root_")) return@registerSkillUnlockEvent

                // 1. Handle General tab special gates (unlocking tool tabs & milestone checks)
                if (categoryId == GENERAL_CATEGORY_ID) {
                    val unlockLink = LINK_BY_UNLOCK_GATE[skillId]
                    if (unlockLink != null) {
                        SkillsAPI.getCategory(unlockLink.categoryId).ifPresent { targetCat ->
                            if (!targetCat.isUnlocked(player)) {
                                targetCat.unlock(player)
                                player.sendSystemMessage(
                                    Component.literal("✦ Tab '${unlockLink.displayName}' sbloccato!")
                                )
                            }
                        }
                        checkAndUnlockMilestone(player, unlockLink)
                        return@registerSkillUnlockEvent
                    }

                    val milestoneLink = LINK_BY_MILESTONE_GATE[skillId]
                    if (milestoneLink != null) {
                        val unlockedCount = countNonRootUnlocked(player, milestoneLink.categoryId)
                        val threshold = SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD
                        if (unlockedCount < threshold) {
                            SkillsAPI.getCategory(GENERAL_CATEGORY_ID).ifPresent { generalCat ->
                                revertingPlayers.add(player.uuid)
                                try {
                                    generalCat.getSkill(skillId).ifPresent { it.lock(player) }
                                } finally {
                                    revertingPlayers.remove(player.uuid)
                                }
                            }
                            player.sendSystemMessage(
                                Component.literal(
                                    "✖ ${milestoneLink.milestoneTitle} richiede $threshold skill sbloccate in '${milestoneLink.displayName}' (attuali: $unlockedCount/$threshold)."
                                )
                            )
                        }
                        return@registerSkillUnlockEvent
                    }
                }

                // 2. Handle normal objective-gated skills (across all 5 tabs)
                var unlockedSuccessfully = true
                if (!EnchantmentObjectivesConfig.isCompleted(player, skillId)) {
                    val bypassCost = EnchLibOverhaulConfig.get().skillTree.bypassObjectiveCost.coerceAtLeast(1)
                    val extraNeeded = (bypassCost - 1).coerceAtLeast(0)
                    SkillsAPI.getCategory(categoryId).ifPresent { category ->
                        if (extraNeeded == 0 || category.getPointsLeft(player) >= extraNeeded) {
                            if (extraNeeded > 0) {
                                category.addExtraPoints(player, -extraNeeded)
                            }
                            player.sendSystemMessage(
                                Component.literal("⚡ Sblocco anticipato di $skillId (-$bypassCost Punti Skill totali).")
                            )
                        } else {
                            unlockedSuccessfully = false
                            revertingPlayers.add(player.uuid)
                            try {
                                category.getSkill(skillId).ifPresent { it.lock(player) }
                                category.addExtraPoints(player, 1)
                            } finally {
                                revertingPlayers.remove(player.uuid)
                            }
                            val progress = EnchantmentObjectivesConfig.describeProgress(player, skillId)
                            player.sendSystemMessage(
                                Component.literal("✖ Obiettivo incompleto per $skillId: $progress (oppure servono $bypassCost Punti Skill per lo skip).")
                            )
                        }
                    }
                }

                // 3. If a skill in Weapons / Tools / Armor / Bows was unlocked, check General milestone progression
                if (unlockedSuccessfully) {
                    val link = LINK_BY_CATEGORY[categoryId]
                    if (link != null) {
                        checkAndUnlockMilestone(player, link)
                    }
                }
            }
        }

        private fun countNonRootUnlocked(player: ServerPlayer, categoryId: Identifier): Int {
            val cat = SkillsAPI.getCategory(categoryId).orElse(null) ?: return 0
            return cat.streamUnlockedSkills(player)
                .filter { !it.id.startsWith("root_") }
                .count()
                .toInt()
        }

        private fun checkAndUnlockMilestone(player: ServerPlayer, link: TabLink) {
            val count = countNonRootUnlocked(player, link.categoryId)
            if (count < SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD) return

            SkillsAPI.getCategory(GENERAL_CATEGORY_ID).ifPresent { generalCat ->
                val gateUnlocked = generalCat.getSkill(link.unlockGateId)
                    .map { it.getState(player) == Skill.State.UNLOCKED }
                    .orElse(false)
                if (!gateUnlocked) return@ifPresent

                generalCat.getSkill(link.milestoneGateId).ifPresent { milestoneSkill ->
                    if (milestoneSkill.getState(player) != Skill.State.UNLOCKED) {
                        milestoneSkill.unlock(player)
                        player.sendSystemMessage(
                            Component.literal(
                                "★ ${link.milestoneTitle} sbloccata in Generale! (${link.displayName}: $count/${SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD} skill)"
                            )
                        )
                    }
                }
            }
        }

        fun awardXp(player: ServerPlayer, amount: Int) {
            SkillsAPI.updateExperienceSources(player, UsageExperienceSource::class.java) { amount }
        }

        fun awardPoints(player: ServerPlayer, points: Int) {
            SkillsAPI.getCategory(GENERAL_CATEGORY_ID).ifPresent { category ->
                category.addExtraPoints(player, points)
            }
        }

        fun unlockCategory(player: ServerPlayer, categoryId: Identifier, displayName: String) {
            SkillsAPI.getCategory(categoryId).ifPresent { category ->
                if (!category.isUnlocked(player)) {
                    category.unlock(player)
                    player.sendSystemMessage(
                        Component.literal("✦ Tab '$displayName' sbloccato!")
                    )
                }
            }
        }

        fun syncPlayerCategoriesAndMilestones(player: ServerPlayer) {
            SkillsAPI.getCategory(GENERAL_CATEGORY_ID).ifPresent { generalCat ->
                if (!generalCat.isUnlocked(player)) {
                    generalCat.unlock(player)
                }
                for (link in TAB_LINKS) {
                    val gateUnlocked = generalCat.getSkill(link.unlockGateId)
                        .map { it.getState(player) == Skill.State.UNLOCKED }
                        .orElse(false)
                    if (gateUnlocked) {
                        SkillsAPI.getCategory(link.categoryId).ifPresent { targetCat ->
                            if (!targetCat.isUnlocked(player)) {
                                targetCat.unlock(player)
                            }
                        }
                        checkAndUnlockMilestone(player, link)
                    }
                }
            }
        }
    }
}
