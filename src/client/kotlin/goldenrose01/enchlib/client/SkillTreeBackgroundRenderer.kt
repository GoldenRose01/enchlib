package goldenrose01.enchlib.client

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.puffish.skillsmod.client.data.ClientCategoryData
import net.puffish.skillsmod.util.Bounds2i
import kotlin.math.hypot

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

    fun render(
        gui: GuiGraphicsExtractor,
        categoryPath: String,
        bounds: Bounds2i,
        data: ClientCategoryData?,
        screenWidth: Int,
        screenHeight: Int
    ) {
        val bMinX = bounds.min().x()
        val bMinY = bounds.min().y()
        val bMaxX = bMinX + bounds.width()
        val bMaxY = bMinY + bounds.height()

        val (visMinX, visMinY, visMaxX, visMaxY) = if (data != null) {
            val invScale = 1f / data.scale.coerceAtLeast(0.05f)
            val cx = data.x.toFloat() + screenWidth / 2f
            val cy = data.y.toFloat() + screenHeight / 2f
            intArrayOf(
                maxOf(bMinX, ((-cx) * invScale).toInt() - TILE * 2),
                maxOf(bMinY, ((-cy) * invScale).toInt() - TILE * 2),
                minOf(bMaxX, ((screenWidth - cx) * invScale).toInt() + TILE * 2),
                minOf(bMaxY, ((screenHeight - cy) * invScale).toInt() + TILE * 2)
            )
        } else {
            intArrayOf(bMinX, bMinY, bMaxX, bMaxY)
        }

        if (visMinX >= visMaxX || visMinY >= visMaxY) return

        val startX = Math.floorDiv(visMinX, TILE) * TILE
        val startY = Math.floorDiv(visMinY, TILE) * TILE
        val endX = (Math.floorDiv(visMaxX, TILE) + 1) * TILE
        val endY = (Math.floorDiv(visMaxY, TILE) + 1) * TILE

        var y = startY
        while (y < endY) {
            var x = startX
            while (x < endX) {
                val tex = pickTexture(categoryPath, x, y)
                gui.blit(
                    RenderPipelines.GUI_TEXTURED,
                    tex,
                    x,
                    y,
                    0f,
                    0f,
                    TILE,
                    TILE,
                    TILE,
                    TILE
                )
                x += TILE
            }
            y += TILE
        }

        // Darken slightly so skill icons and connections remain crisp and readable
        gui.fill(startX, startY, endX, endY, 0x6A000000)
    }

    private fun hash01(tx: Int, ty: Int): Double {
        var h = tx * 374761393 + ty * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h and 0xFFFF) / 65535.0)
    }

    private fun pickTexture(categoryPath: String, wx: Int, wy: Int): Identifier {
        val tx = Math.floorDiv(wx, TILE)
        val ty = Math.floorDiv(wy, TILE)
        val jitter = (hash01(tx, ty) - 0.5) * 40.0
        val cx = wx + TILE * 0.5
        val cy = wy + TILE * 0.5
        val dist = hypot(cx, cy) + jitter

        // 1. Center around root (0, 0): Crying Obsidian for Fusion Altar, Dirt for others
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

        // 4. Bottom-Left / South-West: Prismarine -> Prismarine Bricks
        if (cx + jitter < -195.0 && cy + jitter > 175.0) {
            return if (cx + jitter < -420.0 || cy + jitter > 360.0) TEX_PRISMARINE_BRICKS else TEX_PRISMARINE
        }

        // 5. Bottom / South: Deepslate
        if (cy + jitter > 210.0 && cx >= -210.0) {
            return TEX_DEEPSLATE
        }

        // 6. Far Left (deep branches in weapons/armor/bows/tools): Stone -> Deepslate transition
        if (categoryPath != "general" && cx + jitter < -650.0) {
            return TEX_DEEPSLATE
        }

        // Default mid-zone: Stone
        return TEX_STONE
    }
}
