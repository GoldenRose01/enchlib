package goldenrose01.enchlib.compat

import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import java.util.concurrent.CopyOnWriteArrayList

/**
 * Bridge unificato per verificare i permessi di protezione del mondo (claim, FTB Chunks, Flan, ecc.)
 * prima di eseguire VeinMiner, AreaMining o TreeCut.
 */
object WorldProtectionBridge {
    fun interface ProtectionProvider {
        fun canBreak(level: ServerLevel, pos: BlockPos, player: ServerPlayer): Boolean
    }

    private val providers = CopyOnWriteArrayList<ProtectionProvider>()

    fun registerProvider(provider: ProtectionProvider) {
        providers.add(provider)
    }

    fun canBreak(level: ServerLevel, pos: BlockPos, player: ServerPlayer): Boolean {
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return false
        return providers.all { it.canBreak(level, pos, player) }
    }
}
