package goldenrose01.enchlib

import net.fabricmc.api.ModInitializer
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback

import net.minecraft.commands.CommandSourceStack

import com.mojang.brigadier.CommandDispatcher

import goldenrose01.enchlib.commands.DebugCommands
import goldenrose01.enchlib.commands.EnchLibCommands
import goldenrose01.enchlib.commands.GameSetCommand
import goldenrose01.enchlib.commands.InspectCommand
import goldenrose01.enchlib.commands.TreeCommand
import goldenrose01.enchlib.config.MobCategoryManager
import goldenrose01.enchlib.config.GlobalConfigIO
import goldenrose01.enchlib.network.ConfigSyncNetworking
import goldenrose01.enchlib.api.EnchantLibAPI
import goldenrose01.enchlib.api.EnchantmentCooldownManager
import goldenrose01.enchlib.config.ConfigValidator
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.crit.CriticalStrikeModule
import goldenrose01.enchlib.menu.ProgressiveEnchantmentMenu
import goldenrose01.enchlib.network.PacketBatcher
import goldenrose01.enchlib.progression.ItemEnchantmentSync
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import goldenrose01.enchlib.progression.ProgressiveUsageEvents
import goldenrose01.enchlib.skills.EnchantmentAdvancementGenerator
import goldenrose01.enchlib.skills.EnchantmentObjectivesConfig
import goldenrose01.enchlib.skills.NativeSkillTree
import goldenrose01.enchlib.skills.SkillTreeLayoutConfig
import goldenrose01.enchlib.tree.TreeCutConfig
import goldenrose01.enchlib.tree.TreeCutHandler
import goldenrose01.enchlib.utils.TickEffectScheduler
import goldenrose01.enchlib.weapons.AxesAreWeaponsConfig
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents

import org.slf4j.LoggerFactory

object Enchlib : ModInitializer {
    const val MOD_ID = "enchlib"
    private val LOGGER = LoggerFactory.getLogger(MOD_ID)

    override fun onInitialize() {
        LOGGER.info("[$MOD_ID] Initializing...")

        ConfigSyncNetworking.register()
        CriticalStrikeModule.register()
        NativeSkillTree.register()
        ProgressiveUsageEvents.register()
        ProgressiveEnchantmentMenu.MENU_TYPE
        TreeCutConfig.load()
        TreeCutHandler.register()
        AxesAreWeaponsConfig.load()
        ServerLifecycleEvents.SERVER_STARTED.register { server ->
            GlobalConfigIO.openWorld(server)
            EnchLibOverhaulConfig.load()
            EnchantmentObjectivesConfig.load()
            SkillTreeLayoutConfig.load()
            if (EnchLibOverhaulConfig.get().skillTree.autoGenerateTreeFromConfig) {
                EnchantmentAdvancementGenerator.exportAdvancements(server)
            }
            TreeCutConfig.load()
            AxesAreWeaponsConfig.load()
            EnchantLibAPI.registerMaxLevelDefaults(loadIntegerDefaults(GlobalConfigIO.readPresetFile("EnchLVLmax.config")))
            EnchantLibAPI.registerRarityDefaults(loadRarityDefaults(GlobalConfigIO.readPresetFile("EnchRarity.config")))
            MobCategoryManager.reload(server)
            ConfigSyncNetworking.serverStarted(server)
            ConfigValidator.validate(server)
        }
        ServerTickEvents.END_SERVER_TICK.register { server ->
            TickEffectScheduler.tick(server)
            ItemEnchantmentSync.tickServer(server)
            if (server.tickCount % 20 == 0) {
                EnchantmentAdvancementGenerator.checkAndGrantRewards(server)
                for (player in server.playerList.players) {
                    NativeSkillTree.tickPlayer(player)
                }
            }
        }
        ServerPlayConnectionEvents.JOIN.register { handler, _, _ ->
            PlayerEnchantmentProgression.onPlayerJoin(handler.player)
            NativeSkillTree.onPlayerJoin(handler.player)
        }
        ServerPlayConnectionEvents.DISCONNECT.register { handler, _ ->
            val playerId = handler.player.uuid
            EnchantmentCooldownManager.clearPlayer(playerId)
            CriticalStrikeModule.clearPlayer(playerId)
            PlayerEnchantmentProgression.onPlayerDisconnect(handler.player)
            PacketBatcher.clear(playerId)
        }
        ServerLifecycleEvents.SERVER_STOPPING.register { server ->
            ConfigSyncNetworking.serverStopping(server)
            PlayerEnchantmentProgression.onServerStopping(server)
            GlobalConfigIO.closeWorld(server)
            MobCategoryManager.clearLoadedWorld()
        }

        // Registrazione comandi (Fabric API v2)
        CommandRegistrationCallback.EVENT.register { dispatcher, _, _ ->
            EnchLibCommands.register(dispatcher)
            DebugCommands.register(dispatcher)
            GameSetCommand.register(dispatcher)
            InspectCommand.register(dispatcher)
            TreeCommand.register(dispatcher)
        }
    }

    private fun loadRarityDefaults(contents: String): Map<String, String> = parseProperties(contents)

    private fun loadIntegerDefaults(contents: String): Map<String, Int> = parseProperties(contents)
        .mapNotNull { (id, value) -> value.toIntOrNull()?.let { id to it } }.toMap()

    private fun parseProperties(contents: String): Map<String, String> = contents.lineSequence()
        .map(String::trim).filter { it.isNotEmpty() && !it.startsWith("#") }
        .mapNotNull { line ->
            val split = line.indexOf('=')
            if (split <= 0) null else line.substring(0, split).trim() to line.substring(split + 1).trim()
        }.toMap()
}
