package goldenrose01.enchlib.commands

import com.mojang.brigadier.CommandDispatcher
import goldenrose01.enchlib.skills.NativeSkillTree
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands.literal
import net.minecraft.network.chat.Component
import net.minecraft.server.level.ServerPlayer

/** /albero: opens EnchLib's skill tree for the player who runs it. */
object TreeCommand {
    fun register(dispatcher: CommandDispatcher<CommandSourceStack>) {
        dispatcher.register(
            literal("albero").executes { ctx ->
                val player = ctx.source.player
                if (player !is ServerPlayer) {
                    ctx.source.sendFailure(Component.literal("Devi essere un giocatore per aprire l'albero."))
                    return@executes 0
                }
                NativeSkillTree.openFor(player)
                1
            }
        )
    }
}
