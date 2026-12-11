package goldenrose01.enchlib.menu

import goldenrose01.enchlib.Enchlib
import goldenrose01.enchlib.config.EnchLibOverhaulConfig
import goldenrose01.enchlib.progression.PlayerEnchantmentProgression
import net.minecraft.core.BlockPos
import net.minecraft.core.Holder
import net.minecraft.core.Registry
import net.minecraft.core.RegistryAccess
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.core.registries.Registries
import net.minecraft.resources.Identifier
import net.minecraft.sounds.SoundEvents
import net.minecraft.sounds.SoundSource
import net.minecraft.world.Container
import net.minecraft.world.SimpleContainer
import net.minecraft.world.entity.player.Inventory
import net.minecraft.world.entity.player.Player
import net.minecraft.world.flag.FeatureFlagSet
import net.minecraft.world.inventory.AbstractContainerMenu
import net.minecraft.world.inventory.ContainerLevelAccess
import net.minecraft.world.inventory.MenuType
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.Enchantment
import net.minecraft.world.item.enchantment.EnchantmentHelper
import net.minecraft.world.item.enchantment.ItemEnchantments
import net.minecraft.world.level.Level
import net.minecraft.world.level.block.Blocks
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity

class ProgressiveEnchantmentMenu @JvmOverloads constructor(
    containerId: Int,
    playerInventory: Inventory,
    private val access: ContainerLevelAccess = ContainerLevelAccess.NULL
) : AbstractContainerMenu(MENU_TYPE, containerId) {

    companion object {
        @JvmField
        val MENU_TYPE: MenuType<ProgressiveEnchantmentMenu> = Registry.register(
            BuiltInRegistries.MENU,
            Identifier.fromNamespaceAndPath(Enchlib.MOD_ID, "progressive_enchanting"),
            MenuType(::ProgressiveEnchantmentMenu, FeatureFlagSet.of())
        )
    }

    private val player: Player = playerInventory.player
    private val container: SimpleContainer = object : SimpleContainer(2) {
        override fun setChanged() {
            super.setChanged()
            slotsChanged(this)
        }
    }

    var nearbyBooksCount: Int = 0
        private set

    init {
        // Slot 0: Equipment to enchant / disenchant
        addSlot(object : Slot(container, 0, 15, 35, Slot.Section.INPUT) {
            override fun getMaxStackSize(): Int = 1
        })
        // Slot 1: Lapis Lazuli or Book
        addSlot(object : Slot(container, 1, 35, 35, Slot.Section.SECOND_INPUT) {
            override fun mayPlace(stack: ItemStack): Boolean =
                stack.`is`(Items.LAPIS_LAZULI) || stack.`is`(Items.BOOK)
        })

        // Player inventory
        for (row in 0 until 3) {
            for (col in 0 until 9) {
                addSlot(Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, 84 + row * 18, Slot.Section.INVENTORY))
            }
        }
        // Hotbar
        for (col in 0 until 9) {
            addSlot(Slot(playerInventory, col, 8 + col * 18, 142, Slot.Section.HOTBAR))
        }

        refreshBookshelves()
    }

    fun getTargetStack(): ItemStack = container.getItem(0)
    fun getIngredientStack(): ItemStack = container.getItem(1)

    fun refreshBookshelves() {
        access.execute { level, pos ->
            nearbyBooksCount = countNearbyBooks(level, pos)
        }
    }

    private fun countNearbyBooks(level: Level, origin: BlockPos): Int {
        val cfg = EnchLibOverhaulConfig.get().tableRework
        val r = cfg.bookshelfRadius.coerceIn(1, 8)
        var count = 0
        for (dx in -r..r) {
            for (dy in -2..3) {
                for (dz in -r..r) {
                    if (dx == 0 && dz == 0) continue
                    val p = origin.offset(dx, dy, dz)
                    val state = level.getBlockState(p)
                    if (state.`is`(Blocks.BOOKSHELF)) {
                        count += 3
                    } else if (cfg.allowChiseledBookshelves) {
                        val be = level.getBlockEntity(p)
                        if (be is ChiseledBookShelfBlockEntity) {
                            count += be.count()
                        }
                    }
                }
            }
        }
        return count
    }

    data class EnchantmentOption(
        val id: String,
        val holder: Holder<Enchantment>,
        val skillLevel: Int,
        val appliedLevel: Int,
        val compatible: Boolean,
        val xpCost: Int,
        val lapisCost: Int
    )

    fun getAvailableOptions(registryAccess: RegistryAccess): List<EnchantmentOption> {
        val stack = getTargetStack()
        if (stack.isEmpty) return emptyList()
        val cfg = EnchLibOverhaulConfig.get().tableRework
        val registry = registryAccess.lookupOrThrow(Registries.ENCHANTMENT)
        val currentEnchants = EnchantmentHelper.getEnchantmentsForCrafting(stack)

        return registry.listElements()
            .filter { holder ->
                holder.value().canEnchant(stack)
            }
            .map { holder ->
                val id = holder.key().identifier().toString()
                val skillLevel = PlayerEnchantmentProgression.getUnlockedLevel(player, id)
                val appliedLevel = currentEnchants.getLevel(holder)
                var compatible = true
                for (existing in currentEnchants.keySet()) {
                    if (existing != holder && !Enchantment.areCompatible(existing, holder)) {
                        compatible = false
                        break
                    }
                }
                EnchantmentOption(
                    id = id,
                    holder = holder,
                    skillLevel = skillLevel,
                    appliedLevel = appliedLevel,
                    compatible = compatible,
                    xpCost = cfg.xpCostPerEnchantment,
                    lapisCost = cfg.lapisCostPerEnchantment
                )
            }
            .sorted(Comparator.comparing<EnchantmentOption, Int> { if (it.skillLevel > 0) 0 else 1 }.thenComparing { it.id })
            .toList()
    }

    fun handleApplyOrRemove(enchantmentId: String, remove: Boolean) {
        val stack = getTargetStack()
        if (stack.isEmpty) return
        val cfg = EnchLibOverhaulConfig.get().tableRework
        val levelAccess = player.level()
        val registry = levelAccess.registryAccess().lookupOrThrow(Registries.ENCHANTMENT)
        val targetId = Identifier.tryParse(enchantmentId) ?: return
        val holder = registry.listElements().filter { it.key().identifier() == targetId }.findFirst().orElse(null) ?: return

        val mutable = ItemEnchantments.Mutable(EnchantmentHelper.getEnchantmentsForCrafting(stack))

        if (remove) {
            if (!cfg.allowDisenchanting || mutable.getLevel(holder) <= 0) return
            mutable.set(holder, 0)
            EnchantmentHelper.setEnchantments(stack, mutable.toImmutable())
            container.setChanged()
            access.execute { lvl, pos ->
                lvl.playSound(null, pos, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 1.0f, 1.0f)
            }
            return
        }

        val skillLevel = PlayerEnchantmentProgression.getUnlockedLevel(player, enchantmentId)
        if (skillLevel <= 0) return
        if (!holder.value().canEnchant(stack)) return

        for (existing in mutable.keySet()) {
            if (existing != holder && !Enchantment.areCompatible(existing, holder)) return
        }

        val ingredient = getIngredientStack()
        if (!player.abilities.instabuild) {
            if (player.experienceLevel < cfg.xpCostPerEnchantment) return
            if (cfg.lapisCostPerEnchantment > 0 && (!ingredient.`is`(Items.LAPIS_LAZULI) || ingredient.count < cfg.lapisCostPerEnchantment)) {
                return
            }
            player.giveExperienceLevels(-cfg.xpCostPerEnchantment)
            if (cfg.lapisCostPerEnchantment > 0) {
                ingredient.shrink(cfg.lapisCostPerEnchantment)
            }
        }

        mutable.set(holder, skillLevel)
        EnchantmentHelper.setEnchantments(stack, mutable.toImmutable())
        container.setChanged()
        access.execute { lvl, pos ->
            lvl.playSound(null, pos, SoundEvents.ENCHANTMENT_TABLE_USE, SoundSource.BLOCKS, 1.0f, 1.0f)
        }
    }

    override fun slotsChanged(container: Container) {
        super.slotsChanged(container)
        refreshBookshelves()
    }

    override fun stillValid(player: Player): Boolean =
        stillValid(access, player, Blocks.ENCHANTING_TABLE)

    override fun quickMoveStack(player: Player, index: Int): ItemStack {
        val slot = slots.getOrNull(index) ?: return ItemStack.EMPTY
        if (!slot.hasItem()) return ItemStack.EMPTY
        val stack = slot.item
        val copy = stack.copy()

        if (index < 2) {
            if (!moveItemStackTo(stack, 2, slots.size, true)) return ItemStack.EMPTY
        } else {
            if (stack.`is`(Items.LAPIS_LAZULI) || stack.`is`(Items.BOOK)) {
                if (!moveItemStackTo(stack, 1, 2, false)) return ItemStack.EMPTY
            } else if (!moveItemStackTo(stack, 0, 1, false)) {
                return ItemStack.EMPTY
            }
        }

        if (stack.isEmpty) slot.setByPlayer(ItemStack.EMPTY) else slot.setChanged()
        if (stack.count == copy.count) return ItemStack.EMPTY
        slot.onTake(player, stack)
        return copy
    }

    override fun removed(player: Player) {
        super.removed(player)
        access.execute { _, _ -> clearContainer(player, container) }
    }
}
