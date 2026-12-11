package goldenrose01.enchlib.client

import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.crit.CriticalStrikeClientParticles
import goldenrose01.enchlib.menu.ProgressiveEnchantmentMenu
import goldenrose01.enchlib.network.OverhaulConfigSyncPayload
import goldenrose01.enchlib.network.PlayerProgressionSyncPayload
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import goldenrose01.enchlib.progression.ProgressiveTooltipHandler
import goldenrose01.enchlib.screen.ProgressiveEnchantmentScreen
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.core.registries.BuiltInClientRegistries
import net.minecraft.client.gui.screens.MenuScreens
import net.minecraft.core.WritableRegistry

object EnchlibClientHooks {
    @JvmStatic
    fun register() {
        @Suppress("UNCHECKED_CAST")
        MenuScreens.register(
            BuiltInClientRegistries.MENU_SCREEN as WritableRegistry<MenuScreens.ScreenConstructor<*, *>>,
            ProgressiveEnchantmentMenu.MENU_TYPE,
            ::ProgressiveEnchantmentScreen
        )
        CriticalStrikeClientParticles.register()
        ProgressiveTooltipHandler.register()

        ClientPlayNetworking.registerGlobalReceiver(OverhaulConfigSyncPayload.TYPE) { payload, context ->
            context.client().execute {
                EnchLibOverhaulConfig.applyClientSnapshot(payload.rawJson)
            }
        }
        ClientPlayNetworking.registerGlobalReceiver(PlayerProgressionSyncPayload.TYPE) { payload, context ->
            context.client().execute {
                PlayerEnchantmentProgression.applyClientSync(payload)
            }
        }
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            EnchLibOverhaulConfig.clearClientSnapshot()
            PlayerEnchantmentProgression.clearClientSync()
        }
    }
}
