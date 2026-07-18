package com.chaoscubed.skillsui;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/** Sent when right-clicking a node - upgradeId is the node under the cursor, used server-side
 * only to confirm it matches the player's actual last purchase (see SkillsMod#tryUndoLastPurchase)
 * so a stray/late click can't undo something else. */
public record UndoLastPurchasePayload(String upgradeId) implements CustomPacketPayload {
	public static final CustomPacketPayload.Type<UndoLastPurchasePayload> TYPE =
			new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath("skillsui", "undo_last_purchase"));

	public static final StreamCodec<RegistryFriendlyByteBuf, UndoLastPurchasePayload> CODEC = StreamCodec.composite(
			ByteBufCodecs.STRING_UTF8, UndoLastPurchasePayload::upgradeId,
			UndoLastPurchasePayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}
}
