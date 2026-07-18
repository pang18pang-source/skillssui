package com.chaoscubed.skillsui;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * requestedTiers is 0 for every normal click (single-tier purchase, toggle, or "buy every
 * affordable tier" under plain Buy Max). Once the player owns Quick Buy, scrolling over a
 * multi-tier node sets a specific desired count client-side, sent here so the server buys
 * exactly that many tiers (capped by affordability/maxTier same as always) instead of maxing out.
 */
public record PurchaseUpgradePayload(String upgradeId, int requestedTiers) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<PurchaseUpgradePayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("skillsui", "purchase_upgrade"));

	public static final StreamCodec<RegistryFriendlyByteBuf, PurchaseUpgradePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, PurchaseUpgradePayload::upgradeId,
			ByteBufCodecs.VAR_INT, PurchaseUpgradePayload::requestedTiers,
			PurchaseUpgradePayload::new);

	public PurchaseUpgradePayload(String upgradeId) {
		this(upgradeId, 0);
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
