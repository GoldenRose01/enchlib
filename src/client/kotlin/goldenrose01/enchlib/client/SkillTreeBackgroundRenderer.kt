package goldenrose01.enchlib.client

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.GuiPipeline
import net.minecraft.resources.Identifier
import kotlin.math.hypot

/**
 * Draws the tiled background of [goldenrose01.enchlib.screen.SkillTreeScreen].
 * Textures are chosen from the tree's world position (layout coordinates), so the
 * biomes stay in place while the player pans and zooms.
 */
object SkillTreeBackgroundRenderer {
    private const val TILE = 16

    private val TEX_DIRT = Identifier.withDefaultNamespace("textures/block/dirt.png")
    private val TEX_STONE = Identifier.withDefaultNamespace("textures/block/stone.png")
    private val TEX_DEEPSLATE = Identifier.withDefaultNamespace("textures/block/deepslate.png")
    private val TEX_NETHERRACK = Identifier.withDefaultNamespace("textures/block/netherrack.png")
    private val TEX_NETHER_BRICKS = Identifier.withDefaultNamespace("textures/block/nether_bricks.png")
    private val TEX_END_STONE = Identifier.withDefaultNamespace("textures/block/end_stone.png")
    private val TEX_END_STONE_BRICKS = Identifier.withDefaultNamespace("textures/block/end_stone_bricks.png")
    private val TEX_PRISMARINE = Identifier.withDefaultNamespace("textures/block/prismarine.png")
    private val TEX_PRISMARINE_BRICKS = Identifier.withDefaultNamespace("textures/block/prismarine_bricks.png")
    private val TEX_CRYING_OBSIDIAN = Identifier.withDefaultNamespace("textures/block/crying_obsidian.png")

    /**
     * @param offX, offY screen position of the tree origin (layout 0,0)
     * @param scale screen pixels per layout unit
     */
    fun render(
        gui: GuiGraphicsExtractor,
        categoryPath: String,
        screenWidth: Int,
        screenHeight: Int,
        offX: Float,
        offY: Float,
        scale: Float
    ) {
        val step = TILE
        var sy = 0
        while (sy < screenHeight) {
            var sx = 0
            while (sx < screenWidth) {
                // Tile centre in layout coordinates, so the texture pattern follows the tree.
                val wx = ((sx + step / 2f) - offX) / scale
                val wy = ((sy + step / 2f) - offY) / scale
                val tex = pickTexture(categoryPath, wx.toDouble(), wy.toDouble(), sx, sy)
                gui.blit(GuiPipeline.TEXTURED, tex, sx, sy, 0f, 0f, step, step, TILE, TILE)
                sx += step
            }
            sy += step
        }
        // Darken slightly so skill nodes and connections remain readable
        gui.fill(0, 0, screenWidth, screenHeight, 0x6A000000)
    }

    private fun hash01(tx: Int, ty: Int): Double {
        var h = tx * 374761393 + ty * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h and 0xFFFF) / 65535.0)
    }

    private fun pickTexture(categoryPath: String, cx: Double, cy: Double, sx: Int, sy: Int): Identifier {
        // Per-tile jitter keeps the biome borders irregular, as in the original tree.
        val jitter = (hash01(Math.floorDiv(sx, TILE), Math.floorDiv(sy, TILE)) - 0.5) * 40.0
        val dist = hypot(cx, cy) + jitter

        // 1. Centre around the root: Crying Obsidian for the fusion altar, Dirt for the others
        if (dist < 155.0) {
            return if (categoryPath == "fusion_altar") TEX_CRYING_OBSIDIAN else TEX_DIRT
        }
        // 2. Top / North: End Stone -> End Stone Bricks
        if (cy + jitter < -215.0 && cx > -360.0 && cx < 360.0) {
            return if (cy + jitter < -380.0) TEX_END_STONE_BRICKS else TEX_END_STONE
        }
        // 3. Right / East: Netherrack -> Nether Bricks
        if (cx + jitter > 235.0 && cy > -240.0 && cy < 240.0) {
            return if (cx + jitter > 420.0) TEX_NETHER_BRICKS else TEX_NETHERRACK
        }
        // 4. Bottom-left / South-west: Prismarine -> Prismarine Bricks
        if (cx + jitter < -195.0 && cy + jitter > 175.0) {
            return if (cx + jitter < -420.0 || cy + jitter > 360.0) TEX_PRISMARINE_BRICKS else TEX_PRISMARINE
        }
        // 5. Bottom / South: Deepslate
        if (cy + jitter > 210.0 && cx >= -210.0) {
            return TEX_DEEPSLATE
        }
        // 6. Far left (deep branches of weapons/armor/bows/tools): Deepslate
        if (categoryPath != "general" && cx + jitter < -650.0) {
            return TEX_DEEPSLATE
        }
        return TEX_STONE
    }
}
