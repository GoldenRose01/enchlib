package goldenrose01.enchlib.screen

import goldenrose01.enchlib.client.SkillTreeBackgroundRenderer
import goldenrose01.enchlib.network.TreeUnlockPayload
import goldenrose01.enchlib.skills.NativeSkillTree
import goldenrose01.enchlib.skills.SkillTreeLayoutConfig
import goldenrose01.enchlib.skills.SkillTreeLayoutConfig.SkillNodeSpec
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * EnchLib's own skill tree screen (replaces the Pufferfish's Skills screen).
 * Drag to pan, mouse wheel to zoom, click an available node to unlock it.
 * The server re-checks every unlock, so this screen only sends requests.
 */
class SkillTreeScreen : Screen(Component.literal("Albero delle Skill")) {

    private val tabIds = listOf(
        NativeSkillTree.GENERAL, "weapons", "armor", "bows", "tools", NativeSkillTree.FUSION_ALTAR
    )
    private var activeTab = NativeSkillTree.GENERAL

    private var originX = 0f
    private var originY = 0f
    private var zoom = 0.6f
    private var dragging = false

    private val tabHeight = 18
    private val tabTop = 6
    private val baseNodeSize = 22f

    private var nodesCache: List<SkillNodeSpec> = emptyList()
    private var nodesById: Map<String, SkillNodeSpec> = emptyMap()
    private var nodesCategory: String = ""

    override fun isPauseScreen(): Boolean = false

    override fun init() {
        super.init()
        originX = width / 2f
        originY = height / 2f + tabHeight / 2f
    }

    private fun nodesOf(categoryId: String): List<SkillNodeSpec> {
        if (nodesCategory != categoryId) {
            nodesCache = SkillTreeLayoutConfig.currentLayout.nodes.filter { it.category == categoryId }
            nodesById = nodesCache.associateBy { it.id }
            nodesCategory = categoryId
        }
        return nodesCache
    }

    private fun unlocked(): Set<String> = NativeSkillTree.clientUnlocked

    private fun nodeSize(node: SkillNodeSpec): Float = baseNodeSize * node.size.toFloat() * zoom

    private fun screenX(node: SkillNodeSpec): Float = originX + node.x * zoom
    private fun screenY(node: SkillNodeSpec): Float = originY + node.y * zoom

    /** Position of a node or of a root node, which sits at the origin of its tab. */
    private fun anchorOf(id: String): Pair<Float, Float>? {
        if (id.startsWith(NativeSkillTree.ROOT_PREFIX)) return originX to originY
        val node = nodesById[id] ?: return null
        return screenX(node) to screenY(node)
    }

    override fun extractBackground(graphics: GuiGraphicsExtractor) {
        SkillTreeBackgroundRenderer.render(graphics, activeTab, width, height, originX, originY, zoom)
    }

    override fun extractRenderState(graphics: GuiGraphicsExtractor) {
        super.extractRenderState(graphics)
        val nodes = nodesOf(activeTab)
        val done = unlocked()

        // Connections first, so nodes are drawn on top of them
        for (node in nodes) {
            val (x2, y2) = screenX(node) to screenY(node)
            for (parent in node.parents) {
                val (x1, y1) = anchorOf(parent) ?: continue
                val lit = NativeSkillTree.isNodeUnlocked(done, parent) && NativeSkillTree.isNodeUnlocked(done, node.id)
                drawLine(graphics, x1, y1, x2, y2, if (lit) LINE_LIT else LINE_DIM)
            }
        }

        val mouseX = graphics.mouseX()
        val mouseY = graphics.mouseY()
        var hovered: SkillNodeSpec? = null
        for (node in nodes) {
            val size = nodeSize(node)
            val cx = screenX(node)
            val cy = screenY(node)
            if (cx < -size || cy < -size || cx > width + size || cy > height + size) continue
            val isDone = NativeSkillTree.isNodeUnlocked(done, node.id)
            val isAvailable = NativeSkillTree.isAvailable(done, node.id)
            val fill = when {
                isDone -> NODE_DONE
                isAvailable -> NODE_AVAILABLE
                else -> NODE_LOCKED
            }
            val half = size / 2f
            val left = (cx - half).toInt()
            val top = (cy - half).toInt()
            val right = (cx + half).toInt()
            val bottom = (cy + half).toInt()
            graphics.fill(left, top, right, bottom, 0xFF000000.toInt())
            graphics.fill(left + 1, top + 1, right - 1, bottom - 1, fill)
            if (size >= 14f) {
                val letter = node.title.firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                graphics.text(font, letter, cx.toInt() - font.width(letter) / 2, cy.toInt() - 4, TEXT_COLOR, false)
            }
            if (mouseX >= left && mouseX <= right && mouseY >= top && mouseY <= bottom) {
                hovered = node
            }
        }

        drawTabs(graphics, mouseX, mouseY)
        hovered?.let { drawTooltip(graphics, it, isDoneNode(it, done), mouseX, mouseY) }

        graphics.text(
            font,
            "Trascina per spostarti · Rotella per zoomare · Clic su una skill per sbloccarla",
            6, height - 12, HINT_COLOR, false
        )
    }

    private fun isDoneNode(node: SkillNodeSpec, done: Set<String>): Boolean =
        NativeSkillTree.isNodeUnlocked(done, node.id)

    private fun tabRect(index: Int): IntArray {
        val w = min(96, (width - 12) / tabIds.size).coerceAtLeast(40)
        val x = 6 + index * w
        return intArrayOf(x, tabTop, x + w - 2, tabTop + tabHeight)
    }

    private fun drawTabs(graphics: GuiGraphicsExtractor, mouseX: Int, mouseY: Int) {
        val done = unlocked()
        tabIds.forEachIndexed { index, id ->
            val (x1, y1, x2, y2) = tabRect(index).let { listOf(it[0], it[1], it[2], it[3]) }
            val open = NativeSkillTree.isCategoryUnlocked(done, id)
            val hovered = mouseX in x1..x2 && mouseY in y1..y2
            val bg = when {
                id == activeTab -> TAB_ACTIVE
                !open -> TAB_LOCKED
                hovered -> TAB_HOVER
                else -> TAB_OPEN
            }
            graphics.fill(x1, y1, x2, y2, bg)
            val title = SkillTreeLayoutConfig.currentLayout.categories.firstOrNull { it.id == id }?.title ?: id
            val label = if (open) title else "$title (bloccata)"
            graphics.text(font, font.plainSubstrByWidth(label, x2 - x1 - 6), x1 + 4, y1 + 5, if (open) TEXT_COLOR else TEXT_DIM, false)
        }
    }

    private fun drawTooltip(graphics: GuiGraphicsExtractor, node: SkillNodeSpec, isDone: Boolean, mouseX: Int, mouseY: Int) {
        val lines = mutableListOf<Pair<String, Int>>()
        lines += node.title to TITLE_COLOR
        val status = when {
            isDone -> "Sbloccata"
            NativeSkillTree.isAvailable(unlocked(), node.id) -> "Disponibile: clicca per sbloccare"
            else -> "Bloccata"
        }
        lines += status to TEXT_DIM
        if (node.description.isNotBlank()) node.description.lines().forEach { lines += it to TEXT_COLOR }
        if (node.objectiveText.isNotBlank()) node.objectiveText.lines().forEach { lines += it to TEXT_DIM }
        if (node.parents.isNotEmpty()) lines += "Richiede: ${node.parents.joinToString(", ")}" to TEXT_DIM

        val maxWidth = 240
        val wrapped = mutableListOf<Pair<String, Int>>()
        for ((text, color) in lines) {
            wrapLine(text, maxWidth).forEach { wrapped += it to color }
        }
        val boxWidth = min(maxWidth + 8, wrapped.maxOf { font.width(it.first) } + 8)
        val boxHeight = wrapped.size * 10 + 8
        val x = min(mouseX + 12, width - boxWidth - 4)
        val y = min(mouseY + 12, height - boxHeight - 4)
        graphics.fill(x, y, x + boxWidth, y + boxHeight, 0xF0100010.toInt())
        var ty = y + 4
        for ((text, color) in wrapped) {
            graphics.text(font, text, x + 4, ty, color, false)
            ty += 10
        }
    }

    /** Greedy word wrap: splits [text] into lines no wider than [maxWidth] pixels. */
    private fun wrapLine(text: String, maxWidth: Int): List<String> {
        if (text.isEmpty()) return listOf("")
        val out = mutableListOf<String>()
        var current = ""
        for (word in text.split(' ')) {
            val candidate = if (current.isEmpty()) word else "$current $word"
            if (font.width(candidate) <= maxWidth || current.isEmpty()) {
                current = candidate
            } else {
                out += current
                current = word
            }
        }
        out += current
        return out
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val mx = event.x().toInt()
        val my = event.y().toInt()
        tabIds.forEachIndexed { index, id ->
            val rect = tabRect(index)
            if (mx in rect[0]..rect[2] && my in rect[1]..rect[3]) {
                if (NativeSkillTree.isCategoryUnlocked(unlocked(), id)) activeTab = id
                return true
            }
        }

        val node = nodesOf(activeTab).minByOrNull { node ->
            val dx = screenX(node) - mx
            val dy = screenY(node) - my
            sqrt(dx * dx + dy * dy)
        }
        if (node != null && abs(screenX(node) - mx) <= nodeSize(node) / 2f && abs(screenY(node) - my) <= nodeSize(node) / 2f) {
            val done = unlocked()
            if (!NativeSkillTree.isNodeUnlocked(done, node.id)) {
                ClientPlayNetworking.send(TreeUnlockPayload(node.id))
            }
            return true
        }

        dragging = true
        return true
    }

    override fun mouseReleased(event: MouseButtonEvent): Boolean {
        dragging = false
        return super.mouseReleased(event)
    }

    override fun mouseDragged(event: MouseButtonEvent, dx: Double, dy: Double): Boolean {
        if (dragging) {
            originX += dx.toFloat()
            originY += dy.toFloat()
            return true
        }
        return super.mouseDragged(event, dx, dy)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val factor = if (scrollY > 0) 1.15f else 1f / 1.15f
        val newZoom = (zoom * factor).coerceIn(0.25f, 2.0f)
        // Zoom around the cursor so the point under it stays put
        originX = mouseX.toFloat() - (mouseX.toFloat() - originX) * (newZoom / zoom)
        originY = mouseY.toFloat() - (mouseY.toFloat() - originY) * (newZoom / zoom)
        zoom = newZoom
        return true
    }

    private fun drawLine(graphics: GuiGraphicsExtractor, x1: Float, y1: Float, x2: Float, y2: Float, color: Int) {
        val dx = x2 - x1
        val dy = y2 - y1
        val steps = max(1, max(abs(dx), abs(dy)).toInt() / 3)
        for (i in 0..steps) {
            val t = i.toFloat() / steps
            val px = (x1 + dx * t).toInt()
            val py = (y1 + dy * t).toInt()
            graphics.fill(px - 1, py - 1, px + 1, py + 1, color)
        }
    }

    companion object {
        private const val TEXT_COLOR = 0xFFEEEEEE.toInt()
        private const val TEXT_DIM = 0xFF999999.toInt()
        private const val TITLE_COLOR = 0xFFFFE588.toInt()
        private const val HINT_COLOR = 0xFFAAAAAA.toInt()
        private const val NODE_DONE = 0xFFBF8C26.toInt()
        private const val NODE_AVAILABLE = 0xFF595856.toInt()
        private const val NODE_LOCKED = 0xFF23211D.toInt()
        private const val LINE_LIT = 0xFFBF8C26.toInt()
        private const val LINE_DIM = 0xFF3A3834.toInt()
        private const val TAB_ACTIVE = 0xFF484266.toInt()
        private const val TAB_OPEN = 0xFF332F47.toInt()
        private const val TAB_HOVER = 0xFF403A5A.toInt()
        private const val TAB_LOCKED = 0xFF1E1D24.toInt()
    }
}
