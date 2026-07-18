package com.chaoscubed.skillsui;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import java.util.List;

/**
 * Clientbound mirror of the server's Undo Purchase history - sent whenever it changes (a
 * purchase went through, an entry was undone, or the whole thing cleared on join). upgradeIds
 * is ordered most-recent-first and only as long as what's actually usable right now - 1 entry
 * normally, up to 3 once Purchase History is owned (see SkillsMod#currentHistoryDepth). Purely
 * so the client can give an honest debug/deny reason on right-click instead of always sending a
 * packet and hoping.
 */
public record LastPurchasePayload(List<String> upgradeIds) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<LastPurchasePayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("skillsui", "last_purchase"));

	public static final StreamCodec<RegistryFriendlyByteBuf, LastPurchasePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), LastPurchasePayload::upgradeIds,
			LastPurchasePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
