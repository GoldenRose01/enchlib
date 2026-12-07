package goldenrose01.enchlib.network

import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier

data class OverhaulConfigSyncPayload(val rawJson: String) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<OverhaulConfigSyncPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<OverhaulConfigSyncPayload>(Identifier.parse("enchlib:overhaul_config_sync"))
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, OverhaulConfigSyncPayload> = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(262_144), OverhaulConfigSyncPayload::rawJson,
            ::OverhaulConfigSyncPayload
        )
    }
}

data class PlayerProgressionSyncPayload(
    val unlockedLevels: HashMap<String, Int>,
    val usageXp: HashMap<String, Int>,
    val skillPoints: Int
) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<PlayerProgressionSyncPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<PlayerProgressionSyncPayload>(Identifier.parse("enchlib:player_progression_sync"))
        private val MAP_CODEC = ByteBufCodecs.map(::HashMap, ByteBufCodecs.stringUtf8(256), ByteBufCodecs.INT)
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, PlayerProgressionSyncPayload> = StreamCodec.composite(
            MAP_CODEC, PlayerProgressionSyncPayload::unlockedLevels,
            MAP_CODEC, PlayerProgressionSyncPayload::usageXp,
            ByteBufCodecs.INT, PlayerProgressionSyncPayload::skillPoints,
            ::PlayerProgressionSyncPayload
        )
    }
}

data class TableApplyEnchantmentPayload(
    val containerId: Int,
    val enchantmentId: String,
    val remove: Boolean
) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<TableApplyEnchantmentPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<TableApplyEnchantmentPayload>(Identifier.parse("enchlib:table_apply_enchantment"))
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TableApplyEnchantmentPayload> = StreamCodec.composite(
            ByteBufCodecs.INT, TableApplyEnchantmentPayload::containerId,
            ByteBufCodecs.stringUtf8(256), TableApplyEnchantmentPayload::enchantmentId,
            ByteBufCodecs.BOOL, TableApplyEnchantmentPayload::remove,
            ::TableApplyEnchantmentPayload
        )
    }
}
