package goldenrose01.enchlib.screen

import goldenrose01.enchlib.menu.ProgressiveEnchantmentMenu
import goldenrose01.enchlib.network.TableApplyEnchantmentPayload
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.client.input.MouseButtonEvent
import net.minecraft.network.chat.Component
import net.minecraft.world.entity.player.Inventory
import kotlin.math.max

class ProgressiveEnchantmentScreen(
    menu: ProgressiveEnchantmentMenu,
    inventory: Inventory,
    title: Component
) : AbstractContainerScreen<ProgressiveEnchantmentMenu>(menu, inventory, title, 230, 166) {

    private var scrollOffset: Int = 0
    private var cachedOptions: List<ProgressiveEnchantmentMenu.EnchantmentOption> = emptyList()

    override fun containerTick() {
        super.containerTick()
        val level = minecraft?.level ?: return
        cachedOptions = menu.getAvailableOptions(level.registryAccess())
        val maxScroll = max(0, cachedOptions.size - 5)
        scrollOffset = scrollOffset.coerceIn(0, maxScroll)
    }

    override fun extractContents(graphics: GuiGraphicsExtractor) {
        val mouseX = graphics.mouseX()
        val mouseY = graphics.mouseY()
        val x = leftPos
        val y = topPos

        // Panel background
        graphics.fill(x, y, x + imageWidth, y + imageHeight, 0xE81C1B22.toInt())
        graphics.fill(x + 1, y + 1, x + imageWidth - 1, y + imageHeight - 1, 0xFF282634.toInt())

        // Slots background
        graphics.fill(x + 14, y + 34, x + 32, y + 52, 0xFF14131A.toInt())
        graphics.fill(x + 34, y + 34, x + 52, y + 52, 0xFF14131A.toInt())

        // Player inventory grid background
        for (row in 0 until 3) {
            for (col in 0 until 9) {
                val sx = x + 7 + col * 18
                val sy = y + 83 + row * 18
                graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF1A1922.toInt())
            }
        }
        for (col in 0 until 9) {
            val sx = x + 7 + col * 18
            val sy = y + 141
            graphics.fill(sx, sy, sx + 18, sy + 18, 0xFF1A1922.toInt())
        }

        super.extractContents(graphics)

        // Enchantment list area
        val listX = x + 62
        val listY = y + 18
        val listW = 160
        val rowH = 12
        val visible = cachedOptions.drop(scrollOffset).take(5)

        if (visible.isEmpty()) {
            graphics.text(font, Component.translatable("gui.enchlib.table.insert_item"), listX + 4, listY + 18, 0xFFAAAAAA.toInt(), false)
        } else {
            visible.forEachIndexed { idx, opt ->
                val ry = listY + idx * rowH
                val hovered = mouseX in listX..(listX + listW) && mouseY in ry until (ry + rowH)
                val bg = when {
                    opt.appliedLevel > 0 -> if (hovered) 0xFF2E5C3B.toInt() else 0xFF22442B.toInt()
                    opt.skillLevel <= 0 -> 0xFF1E1D24.toInt()
                    !opt.compatible -> 0xFF4A2323.toInt()
                    hovered -> 0xFF484266.toInt()
                    else -> 0xFF332F47.toInt()
                }
                graphics.fill(listX, ry, listX + listW, ry + rowH - 1, bg)
                val name = opt.holder.value().description().string
                val label = when {
                    opt.appliedLevel > 0 -> "$name Lv.${opt.appliedLevel} [x]"
                    opt.skillLevel > 0 -> "$name Lv.${opt.skillLevel}"
                    else -> "$name [Locked]"
                }
                val color = when {
                    opt.appliedLevel > 0 -> 0xFF88FF99.toInt()
                    opt.skillLevel <= 0 -> 0xFF777777.toInt()
                    !opt.compatible -> 0xFFFF7777.toInt()
                    else -> 0xFFFFE588.toInt()
                }
                graphics.text(font, label.take(26), listX + 3, ry + 2, color, false)
            }
        }
    }

    override fun mouseClicked(event: MouseButtonEvent, doubleClick: Boolean): Boolean {
        val listX = leftPos + 62
        val listY = topPos + 18
        val listW = 160
        val rowH = 12
        val mx = event.x()
        val my = event.y()
        if (mx >= listX && mx <= listX + listW && my >= listY && my < listY + 5 * rowH) {
            val row = ((my - listY) / rowH).toInt()
            val opt = cachedOptions.getOrNull(scrollOffset + row)
            if (opt != null) {
                val remove = opt.appliedLevel > 0
                if (remove || (opt.skillLevel > 0 && opt.compatible)) {
                    ClientPlayNetworking.send(TableApplyEnchantmentPayload(menu.containerId, opt.id, remove))
                    return true
                }
            }
        }
        return super.mouseClicked(event, doubleClick)
    }

    override fun mouseScrolled(mouseX: Double, mouseY: Double, scrollX: Double, scrollY: Double): Boolean {
        val maxScroll = max(0, cachedOptions.size - 5)
        scrollOffset = (scrollOffset - scrollY.toInt()).coerceIn(0, maxScroll)
        return true
    }
}
