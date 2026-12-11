package goldenrose01.enchlib.client

import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.renderer.RenderPipelines
import net.minecraft.resources.Identifier
import net.puffish.skillsmod.client.data.ClientCategoryData
import net.puffish.skillsmod.util.Bounds2i
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot

object SkillTreeBackgroundRenderer {
    private const val TILE = 16

    private val TEXTURES = arrayOf(
        Identifier.withDefaultNamespace("textures/block/dirt.png"),                  // 0
        Identifier.withDefaultNamespace("textures/block/stone.png"),                 // 1
        Identifier.withDefaultNamespace("textures/block/deepslate.png"),             // 2
        Identifier.withDefaultNamespace("textures/block/cobbled_deepslate.png"),     // 3
        Identifier.withDefaultNamespace("textures/block/netherrack.png"),            // 4
        Identifier.withDefaultNamespace("textures/block/nether_bricks.png"),         // 5
        Identifier.withDefaultNamespace("textures/block/end_stone.png"),             // 6
        Identifier.withDefaultNamespace("textures/block/end_stone_bricks.png"),      // 7
        Identifier.withDefaultNamespace("textures/block/prismarine.png"),            // 8
        Identifier.withDefaultNamespace("textures/block/prismarine_bricks.png"),     // 9
        Identifier.withDefaultNamespace("textures/block/crying_obsidian.png")        // 10
    )

    private const val TEX_DIRT = 0
    private const val TEX_STONE = 1
    private const val TEX_DEEPSLATE = 2
    private const val TEX_COBBLED_DEEPSLATE = 3
    private const val TEX_NETHERRACK = 4
    private const val TEX_NETHER_BRICKS = 5
    private const val TEX_END_STONE = 6
    private const val TEX_END_STONE_BRICKS = 7
    private const val TEX_PRISMARINE = 8
    private const val TEX_PRISMARINE_BRICKS = 9
    private const val TEX_CRYING_OBSIDIAN = 10

    // Frame-to-frame tile grid cache (avoids recomputing noise when camera stays in the same tile window)
    private var cachedCategory: String = ""
    private var cachedStartTx: Int = 0
    private var cachedStartTy: Int = 0
    private var cachedCols: Int = 0
    private var cachedRows: Int = 0
    private var cachedGrid: IntArray = IntArray(0)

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

        val visMinX: Int
        val visMinY: Int
        val visMaxX: Int
        val visMaxY: Int
        if (data != null) {
            val invScale = 1f / data.scale.coerceAtLeast(0.05f)
            val cx = data.x.toFloat() + screenWidth / 2f
            val cy = data.y.toFloat() + screenHeight / 2f
            visMinX = maxOf(bMinX, ((-cx) * invScale).toInt() - TILE * 2)
            visMinY = maxOf(bMinY, ((-cy) * invScale).toInt() - TILE * 2)
            visMaxX = minOf(bMaxX, ((screenWidth - cx) * invScale).toInt() + TILE * 2)
            visMaxY = minOf(bMaxY, ((screenHeight - cy) * invScale).toInt() + TILE * 2)
        } else {
            visMinX = bMinX
            visMinY = bMinY
            visMaxX = bMaxX
            visMaxY = bMaxY
        }

        if (visMinX >= visMaxX || visMinY >= visMaxY) return

        val startTx = Math.floorDiv(visMinX, TILE)
        val startTy = Math.floorDiv(visMinY, TILE)
        val endTx = Math.floorDiv(visMaxX, TILE) + 1
        val endTy = Math.floorDiv(visMaxY, TILE) + 1
        val cols = endTx - startTx
        val rows = endTy - startTy
        if (cols <= 0 || rows <= 0) return

        val grid = getOrComputeGrid(categoryPath, startTx, startTy, cols, rows)

        var idx = 0
        for (ry in 0 until rows) {
            val wy = (startTy + ry) * TILE
            for (rx in 0 until cols) {
                val wx = (startTx + rx) * TILE
                gui.blit(
                    RenderPipelines.GUI_TEXTURED,
                    TEXTURES[grid[idx++]],
                    wx,
                    wy,
                    0f,
                    0f,
                    TILE,
                    TILE,
                    TILE,
                    TILE
                )
            }
        }

        gui.fill(startTx * TILE, startTy * TILE, endTx * TILE, endTy * TILE, 0x5E000000)
    }

    private fun getOrComputeGrid(
        categoryPath: String,
        startTx: Int,
        startTy: Int,
        cols: Int,
        rows: Int
    ): IntArray {
        val total = cols * rows
        if (cachedCategory == categoryPath &&
            cachedStartTx == startTx &&
            cachedStartTy == startTy &&
            cachedCols == cols &&
            cachedRows == rows &&
            cachedGrid.size >= total
        ) {
            return cachedGrid
        }

        if (cachedGrid.size < total) {
            cachedGrid = IntArray(total)
        }
        var idx = 0
        for (ry in 0 until rows) {
            val wy = (startTy + ry) * TILE
            for (rx in 0 until cols) {
                val wx = (startTx + rx) * TILE
                cachedGrid[idx++] = pickTextureIndex(categoryPath, wx, wy)
            }
        }
        cachedCategory = categoryPath
        cachedStartTx = startTx
        cachedStartTy = startTy
        cachedCols = cols
        cachedRows = rows
        return cachedGrid
    }

    private fun hash01(ix: Int, iy: Int): Double {
        var h = ix * 374761393 + iy * 668265263
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h and 0xFFFF) / 65535.0)
    }

    private fun smoothNoise(x: Double, y: Double): Double {
        val x0 = floor(x).toInt()
        val y0 = floor(y).toInt()
        val fx = x - x0
        val fy = y - y0
        val ux = fx * fx * (3.0 - 2.0 * fx)
        val uy = fy * fy * (3.0 - 2.0 * fy)

        val n00 = hash01(x0, y0)
        val n10 = hash01(x0 + 1, y0)
        val n01 = hash01(x0, y0 + 1)
        val n11 = hash01(x0 + 1, y0 + 1)

        val nx0 = n00 + (n10 - n00) * ux
        val nx1 = n01 + (n11 - n01) * ux
        return nx0 + (nx1 - nx0) * uy
    }

    private fun pickTextureIndex(categoryPath: String, wx: Int, wy: Int): Int {
        val cx = wx + TILE * 0.5
        val cy = wy + TILE * 0.5
        val wave = (smoothNoise(cx / 80.0, cy / 80.0) - 0.5) * 34.0
        val dist = hypot(cx, cy) + wave

        if (dist < 145.0) {
            return if (categoryPath == "fusion_altar") TEX_CRYING_OBSIDIAN else TEX_DIRT
        }

        if (categoryPath == "general") {
            return if (cy + wave < -230.0 || cy + wave > 230.0 || abs(cx) + wave > 470.0) {
                TEX_DEEPSLATE
            } else {
                TEX_STONE
            }
        }

        if (cy + wave < -200.0 && cx > -320.0 && cx < 320.0) {
            return if (cy + wave < -370.0) TEX_END_STONE_BRICKS else TEX_END_STONE
        }

        if (cx + wave > 220.0 && cy > -210.0 && cy < 210.0) {
            return if (cx + wave > 410.0) TEX_NETHER_BRICKS else TEX_NETHERRACK
        }

        if (cx + wave < -190.0 && cy + wave > 165.0) {
            return if (cx + wave < -410.0 || cy + wave > 360.0) TEX_PRISMARINE_BRICKS else TEX_PRISMARINE
        }

        if (cy + wave > 200.0 && cx >= -190.0) {
            return if (cy + wave > 460.0) TEX_COBBLED_DEEPSLATE else TEX_DEEPSLATE
        }

        if (cx + wave < -640.0) {
            return TEX_DEEPSLATE
        }

        return TEX_STONE
    }
}
