package goldenrose01.enchlib.item

import net.minecraft.core.component.DataComponents
import net.minecraft.nbt.CompoundTag
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.component.CustomData

/**
 * Helper sicuro per leggere e scrivere dati custom sugli ItemStack tramite DataComponents.CUSTOM_DATA.
 */
object EnchantmentDataHelper {
    private const val ROOT_KEY = "enchlib_data"

    fun putInt(stack: ItemStack, key: String, value: Int) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack) { tag ->
            val root = tag.getCompound(ROOT_KEY).orElseGet { CompoundTag() }
            root.putInt(key, value)
            tag.put(ROOT_KEY, root)
        }
    }

    fun getInt(stack: ItemStack, key: String, default: Int = 0): Int {
        val customData = stack.get(DataComponents.CUSTOM_DATA) ?: return default
        val tag = customData.copyTag()
        val root = tag.getCompound(ROOT_KEY).orElse(null) ?: return default
        return root.getInt(key).orElse(default)
    }

    fun putString(stack: ItemStack, key: String, value: String) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack) { tag ->
            val root = tag.getCompound(ROOT_KEY).orElseGet { CompoundTag() }
            root.putString(key, value)
            tag.put(ROOT_KEY, root)
        }
    }

    fun getString(stack: ItemStack, key: String, default: String = ""): String {
        val customData = stack.get(DataComponents.CUSTOM_DATA) ?: return default
        val tag = customData.copyTag()
        val root = tag.getCompound(ROOT_KEY).orElse(null) ?: return default
        return root.getString(key).orElse(default)
    }
}
