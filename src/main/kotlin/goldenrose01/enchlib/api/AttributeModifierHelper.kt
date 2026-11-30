package goldenrose01.enchlib.api

import net.minecraft.core.Holder
import net.minecraft.resources.Identifier
import net.minecraft.world.entity.LivingEntity
import net.minecraft.world.entity.ai.attributes.Attribute
import net.minecraft.world.entity.ai.attributes.AttributeModifier

/**
 * Helper per applicare/rimuovere modificatori di attributi legati al livello di un incantamento.
 */
object AttributeModifierHelper {

    fun applyOrUpdate(
        entity: LivingEntity,
        attribute: Holder<Attribute>,
        modifierId: Identifier,
        amountPerLevel: Double,
        level: Int,
        operation: AttributeModifier.Operation = AttributeModifier.Operation.ADD_VALUE
    ) {
        val instance = entity.getAttribute(attribute) ?: return
        instance.removeModifier(modifierId)
        if (level > 0) {
            instance.addTransientModifier(
                AttributeModifier(modifierId, amountPerLevel * level, operation)
            )
        }
    }

    fun remove(entity: LivingEntity, attribute: Holder<Attribute>, modifierId: Identifier) {
        entity.getAttribute(attribute)?.removeModifier(modifierId)
    }
}
