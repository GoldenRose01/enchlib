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

    private val CATEGORY_PATHS = listOf("general", "weapons", "armor", "bows", "tools", "fusion_altar")
    private val CATEGORY_IDS = CATEGORY_PATHS.map { Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, it) }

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
            EnchLogger.info("Integrazione Pufferfish's Skills (Trial-Based, 0 Skill Points) registrata con successo.")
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
        // Trial-based progression: skills cost 0 points and unlock automatically upon completing objectives.
    }

    fun onPlayerJoin(player: ServerPlayer) {
        if (!initialized || !isAvailable()) return
        runCatching {
            PuffishBridge.syncPlayerCategoriesAndMilestones(player)
            PuffishBridge.evaluateAndAutoUnlock(player)
        }
    }

    fun tickPlayer(player: ServerPlayer) {
        if (!initialized || !isAvailable()) return
        runCatching { PuffishBridge.evaluateAndAutoUnlock(player) }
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

        private fun displayTitle(skillId: String): String =
            SkillTreeLayoutConfig.findNode(skillId)?.title ?: skillId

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

                // 1. Handle Milestone Gates in General
                if (categoryId == GENERAL_CATEGORY_ID) {
                    val milestoneLink = LINK_BY_MILESTONE_GATE[skillId]
                    if (milestoneLink != null) {
                        val unlockedCount = countNonRootUnlocked(player, milestoneLink.categoryId)
                        val threshold = SkillTreeLayoutConfig.MILESTONE_SKILL_THRESHOLD
                        if (unlockedCount < threshold) {
                            revertSkill(player, GENERAL_CATEGORY_ID, skillId)
                            player.sendSystemMessage(
                                Component.literal(
                                    "✖ ${milestoneLink.milestoneTitle} bloccata:\n• Prova: Sblocca skill in '${milestoneLink.displayName}' ($unlockedCount/$threshold)"
                                )
                            )
                        }
                        return@registerSkillUnlockEvent
                    }
                }

                // 2. Check trial/objective completion (no skill points bypass)
                if (!EnchantmentObjectivesConfig.isCompleted(player, skillId)) {
                    revertSkill(player, categoryId, skillId)
                    val progress = EnchantmentObjectivesConfig.describeProgress(player, skillId)
                    player.sendSystemMessage(
                        Component.literal("✖ Prova incompleta per '${displayTitle(skillId)}':\n$progress")
                    )
                    return@registerSkillUnlockEvent
                }

                // 3. If a Tab Unlock Gate in General succeeded, unlock that tab
                if (categoryId == GENERAL_CATEGORY_ID) {
                    val unlockLink = LINK_BY_UNLOCK_GATE[skillId]
                    if (unlockLink != null) {
                        unlockCategory(player, unlockLink.categoryId, unlockLink.displayName)
                        checkAndUnlockMilestone(player, unlockLink)
                    }
                }

                // 4. If a skill in Weapons / Tools / Armor / Bows was unlocked, check General milestone progression
                val link = LINK_BY_CATEGORY[categoryId]
                if (link != null) {
                    checkAndUnlockMilestone(player, link)
                }
            }
        }

        private fun revertSkill(player: ServerPlayer, categoryId: Identifier, skillId: String) {
            SkillsAPI.getCategory(categoryId).ifPresent { category ->
                revertingPlayers.add(player.uuid)
                try {
                    category.getSkill(skillId).ifPresent { it.lock(player) }
                } finally {
                    revertingPlayers.remove(player.uuid)
                }
            }
        }

        fun evaluateAndAutoUnlock(player: ServerPlayer) {
            val snapshot = EnchantmentObjectivesConfig.PlayerSnapshot.capture(player)
            var unlockedAny = true
            var passes = 0
            while (unlockedAny && passes < 4) {
                unlockedAny = false
                passes++
                for (catId in CATEGORY_IDS) {
                    val category = SkillsAPI.getCategory(catId).orElse(null) ?: continue
                    if (!category.isUnlocked(player)) continue

                    val candidates = category.streamSkills()
                        .filter { skill ->
                            val id = skill.id
                            !id.startsWith("root_") &&
                                id !in LINK_BY_MILESTONE_GATE &&
                                (skill.getState(player) == Skill.State.AVAILABLE || skill.getState(player) == Skill.State.AFFORDABLE) &&
                                EnchantmentObjectivesConfig.isCompleted(player, id, snapshot)
                        }
                        .toList()

                    for (skill in candidates) {
                        skill.unlock(player)
                        if (skill.getState(player) == Skill.State.UNLOCKED) {
                            unlockedAny = true
                            player.sendSystemMessage(
                                Component.literal("✔ Prova superata! Skill sbloccata: ${displayTitle(skill.id)}")
                            )
                        }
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
