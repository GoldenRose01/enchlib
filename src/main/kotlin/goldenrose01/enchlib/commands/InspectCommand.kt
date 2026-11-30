package goldenrose01.enchlib.commands

import com.mojang.brigadier.CommandDispatcher
import goldenrose01.enchlib.config.ConfigValidator
import goldenrose01.enchlib.config.DatapackExporter
import goldenrose01.enchlib.config.PresetManager
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.world.item.enchantment.EnchantmentHelper

/**
 * Comandi di ispezione, validazione, preset ed export datapack.
 */
object InspectCommand {
    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            Commands.literal("enchlib_tools")
                .then(
                    Commands.literal("inspect")
                        .executes { ctx ->
                            val player = ctx.source.playerOrException
                            val stack = player.mainHandItem
                            if (stack.isEmpty) {
                                ctx.source.sendFailure(Component.literal("Tieni un oggetto in mano per ispezionarlo."))
                                return@executes 0
                            }
                            val itemId = BuiltInRegistries.ITEM.getKey(stack.item)
                            val enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack)
                            val enchList = enchants.entrySet().joinToString(", ") { (holder, lvl) ->
                                "${holder.registeredName}:$lvl"
                            }.ifEmpty { "nessuno" }

                            ctx.source.sendSuccess({
                                Component.literal("Item: $itemId | Preset: ${PresetManager.activeProfile.id} | Incantamenti: $enchList")
                            }, false)
                            1
                        }
                )
                .then(
                    Commands.literal("validate")
                        .executes { ctx ->
                            val report = ConfigValidator.validate(ctx.source.server)
                            if (report.isClean) {
                                ctx.source.sendSuccess({ Component.literal("Validazione EnchLib completata: 0 avvisi.") }, false)
                            } else {
                                ctx.source.sendSuccess({ Component.literal("Validazione: ${report.warnings.size} avvisi (vedi log).") }, false)
                            }
                            1
                        }
                )
                .then(
                    Commands.literal("export_datapack")
                        .executes { ctx ->
                            val path = DatapackExporter.exportToWorld(ctx.source.server)
                            ctx.source.sendSuccess({ Component.literal("Datapack esportato in: $path") }, false)
                            1
                        }
                )
        )
    }
}
