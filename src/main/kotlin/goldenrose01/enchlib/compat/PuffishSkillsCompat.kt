package goldenrose01.enchlib.compat

import goldenrose01.enchlib.Enchlib
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import goldenrose01.enchlib.utils.EnchLogger
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.resources.Identifier
import net.minecraft.server.level.ServerPlayer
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

object PuffishSkillsCompat {
    private val CATEGORY_ID: Identifier = Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "enchanting")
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
            initialized = true
            EnchLogger.info("Integrazione Pufferfish's Skills registrata con successo.")
        }.onFailure {
            EnchLogger.warn("Impossibile registrare integrazione Pufferfish's Skills: ${it.message}")
        }
    }

    fun awardUsageExperience(player: ServerPlayer, amount: Int) {
        if (!initialized || !isAvailable() || amount <= 0) return
        runCatching { PuffishBridge.awardXp(player, amount) }
    }

    fun awardSkillPoints(player: ServerPlayer, points: Int) {
        if (!initialized || !isAvailable() || points <= 0) return
        runCatching { PuffishBridge.awardPoints(player, points) }
    }

    private object PuffishBridge {
        private class UsageExperienceSource : ExperienceSource {
            override fun dispose(context: ExperienceSourceDisposeContext) {}
        }

        private class UnlockEnchantmentReward(
            private val enchantmentId: String,
            private val maxLevel: Int
        ) : Reward {
            override fun update(context: RewardUpdateContext) {
                val player = context.player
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
        }

        fun awardXp(player: ServerPlayer, amount: Int) {
            SkillsAPI.updateExperienceSources(player, UsageExperienceSource::class.java) { amount }
        }

        fun awardPoints(player: ServerPlayer, points: Int) {
            SkillsAPI.getCategory(CATEGORY_ID).ifPresent { category ->
                category.addExtraPoints(player, points)
            }
        }
    }
}
