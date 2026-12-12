package goldenrose01.enchlib.network

import net.minecraft.network.RegistryFriendlyByteBuf
import net.minecraft.network.codec.ByteBufCodecs
import net.minecraft.network.codec.StreamCodec
import net.minecraft.network.protocol.common.custom.CustomPacketPayload
import net.minecraft.resources.Identifier

/** Client -> server: request to unlock one node of EnchLib's skill tree. */
data class TreeUnlockPayload(val nodeId: String) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<TreeUnlockPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<TreeUnlockPayload>(Identifier.parse("enchlib:tree_unlock"))
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TreeUnlockPayload> = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(256), TreeUnlockPayload::nodeId,
            ::TreeUnlockPayload
        )
    }
}

/** Server -> client: the unlocked node ids of the player, one per line. */
data class TreeSyncPayload(val unlockedJoined: String) : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<TreeSyncPayload> = TYPE

    companion object {
        val TYPE = CustomPacketPayload.Type<TreeSyncPayload>(Identifier.parse("enchlib:tree_sync"))
        val CODEC: StreamCodec<RegistryFriendlyByteBuf, TreeSyncPayload> = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(1_000_000), TreeSyncPayload::unlockedJoined,
            ::TreeSyncPayload
        )
    }
}

/** Server -> client: open the skill tree screen (sent by the /albero command). */
object OpenTreePayload : CustomPacketPayload {
    override fun type(): CustomPacketPayload.Type<OpenTreePayload> = TYPE

    val TYPE = CustomPacketPayload.Type<OpenTreePayload>(Identifier.parse("enchlib:tree_open"))
    val CODEC: StreamCodec<RegistryFriendlyByteBuf, OpenTreePayload> = StreamCodec.unit(OpenTreePayload)
}
