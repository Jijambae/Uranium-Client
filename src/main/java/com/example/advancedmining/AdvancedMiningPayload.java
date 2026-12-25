package com.example.advancedmining;

import com.example.TemplateMod;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Small, bounded C2S request. The client sends only a seed and user-facing limits;
 * the server resolves the block type and performs every validation itself.
 */
public record AdvancedMiningPayload(
        int action,
        BlockPos seed,
        int mode,
        int maxBlocks,
        int scanDepth,
        int radius,
        int reachCm,
        boolean diagonal,
        boolean oresOnly
) implements CustomPacketPayload {
    public static final int ACTION_STOP = 0;
    public static final int ACTION_START = 1;

    public static final int MODE_VEIN = 0;
    public static final int MODE_BRANCH = 1;
    public static final int MODE_EXCAVATE = 2;

    public static final Type<AdvancedMiningPayload> TYPE =
            new Type<>(TemplateMod.id("advanced_mining"));

    public static final StreamCodec<RegistryFriendlyByteBuf, AdvancedMiningPayload> CODEC =
            StreamCodec.of(AdvancedMiningPayload::write, AdvancedMiningPayload::new);

    public AdvancedMiningPayload(RegistryFriendlyByteBuf buf) {
        this(buf.readVarInt(), buf.readBlockPos(), buf.readVarInt(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
                buf.readVarInt(), buf.readBoolean(), buf.readBoolean());
    }

    private static void write(RegistryFriendlyByteBuf buf, AdvancedMiningPayload payload) {
        buf.writeVarInt(payload.action);
        buf.writeBlockPos(payload.seed);
        buf.writeVarInt(payload.mode);
        buf.writeVarInt(payload.maxBlocks);
        buf.writeVarInt(payload.scanDepth);
        buf.writeVarInt(payload.radius);
        buf.writeVarInt(payload.reachCm);
        buf.writeBoolean(payload.diagonal);
        buf.writeBoolean(payload.oresOnly);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
