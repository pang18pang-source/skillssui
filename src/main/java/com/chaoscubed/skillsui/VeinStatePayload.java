package com.chaoscubed.skillsui;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Clientbound: tells the client whether a toggleable upgrade (e.g. Hidden Vein) is currently
 *  enabled, so the GUI can show "Enabled | Unlocked" / "Disabled | Unlocked" correctly without
 *  it affecting the advancement's own criteria/requirements (which would skew its progress bar). */
public record VeinStatePayload(String upgradeId, boolean enabled) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<VeinStatePayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("skillsui", "vein_state"));

	public static final StreamCodec<RegistryFriendlyByteBuf, VeinStatePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, VeinStatePayload::upgradeId,
			ByteBufCodecs.BOOL, VeinStatePayload::enabled,
			VeinStatePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
