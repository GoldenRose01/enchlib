package goldenrose01.enchlib.mining

import net.minecraft.core.BlockPos
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.Block
import java.util.ArrayDeque

/**
 * Utility riutilizzabile per VeinMiner / Ore Excavation.
 * Scava blocchi adiacenti dello stesso tipo fino a [maxBlocks].
 */
object VeinMinerHandler {

    @Volatile
    var defaultMaxBlocks: Int = 32

    fun mineVein(
        level: ServerLevel,
        origin: BlockPos,
        targetBlock: Block,
        player: ServerPlayer,
        tool: ItemStack,
        maxBlocks: Int = defaultMaxBlocks
    ): Int {
        if (maxBlocks <= 1) return 0
        val visited = HashSet<BlockPos>()
        val queue = ArrayDeque<BlockPos>()
        visited.add(origin)
        queue.add(origin)

        var broken = 0
        while (queue.isNotEmpty() && broken < maxBlocks) {
            val current = queue.removeFirst()
            if (current != origin) {
                val state = level.getBlockState(current)
                if (state.block != targetBlock) continue
                if (!player.mayBuild() || !level.mayInteract(player, current)) continue
                if (level.destroyBlock(current, true, player)) {
                    broken++
                    tool.hurtAndBreak(1, player, player.usedItemHand)
                    if (tool.isEmpty) break
                }
            }

            for (dx in -1..1) {
                for (dy in -1..1) {
                    for (dz in -1..1) {
                        if (dx == 0 && dy == 0 && dz == 0) continue
                        val next = current.offset(dx, dy, dz)
                        if (next !in visited && level.getBlockState(next).block == targetBlock) {
                            visited.add(next)
                            queue.add(next)
                        }
                    }
                }
            }
        }
        return broken
    }
}
