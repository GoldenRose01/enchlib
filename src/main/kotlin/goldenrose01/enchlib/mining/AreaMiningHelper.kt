package goldenrose01.enchlib.mining

import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.server.level.ServerLevel
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.ItemStack

/**
 * Helper per scavo in area (es. 3x3 Hammer) e calcolo posizioni rispetto alla faccia colpita.
 */
object AreaMiningHelper {

    fun getAreaPositions(center: BlockPos, face: Direction, radius: Int = 1): List<BlockPos> {
        val positions = mutableListOf<BlockPos>()
        for (a in -radius..radius) {
            for (b in -radius..radius) {
                if (a == 0 && b == 0) continue
                val pos = when (face.axis) {
                    Direction.Axis.Y -> center.offset(a, 0, b)
                    Direction.Axis.X -> center.offset(0, a, b)
                    Direction.Axis.Z -> center.offset(a, b, 0)
                }
                positions.add(pos)
            }
        }
        return positions
    }

    fun mineArea(
        level: ServerLevel,
        center: BlockPos,
        face: Direction,
        player: ServerPlayer,
        tool: ItemStack,
        radius: Int = 1
    ): Int {
        var broken = 0
        for (pos in getAreaPositions(center, face, radius)) {
            val state = level.getBlockState(pos)
            if (state.isAir || state.getDestroySpeed(level, pos) < 0) continue
            if (!player.mayBuild() || !level.mayInteract(player, pos)) continue
            if (level.destroyBlock(pos, true, player)) {
                broken++
                tool.hurtAndBreak(1, player, player.usedItemHand)
                if (tool.isEmpty) break
            }
        }
        return broken
    }
}
