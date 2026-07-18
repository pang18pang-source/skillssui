package com.chaoscubed.skillsui;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Server -> client: tells the client whether it owns a given upgrade, for purely client-side
 * mechanics (like Enchant Insight) that can't check advancement progress directly without
 * reaching into private client fields. Sent on join for every owned upgrade, and again
 * whenever ownership changes (purchase or reset). */
public record UpgradeOwnedPayload(String upgradeId, boolean owned) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<UpgradeOwnedPayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("skillsui", "upgrade_owned"));

	public static final StreamCodec<RegistryFriendlyByteBuf, UpgradeOwnedPayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, UpgradeOwnedPayload::upgradeId,
			ByteBufCodecs.BOOL, UpgradeOwnedPayload::owned,
			UpgradeOwnedPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
