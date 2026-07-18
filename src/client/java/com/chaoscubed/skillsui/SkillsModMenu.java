package com.chaoscubed.skillsui;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import me.shedaniel.clothconfig2.api.ConfigBuilder;
import me.shedaniel.clothconfig2.api.ConfigCategory;
import me.shedaniel.clothconfig2.api.ConfigEntryBuilder;
import net.minecraft.network.chat.Component;

/** Debug toggles for testing, reachable from Mods > Skills > Config in singleplayer. */
public class SkillsModMenu implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return parent -> {
			ConfigBuilder builder = ConfigBuilder.create()
					.setParentScreen(parent)
					.setTitle(Component.literal("Skills Debug"));
			ConfigCategory category = builder.getOrCreateCategory(Component.literal("Debug"));
			ConfigEntryBuilder entryBuilder = ConfigEntryBuilder.create();

			category.addEntry(entryBuilder.startBooleanToggle(Component.literal("Free purchases (skip XP cost)"), SkillsConfig.freePurchases)
					.setDefaultValue(false)
					.setTooltip(Component.literal("Purchases won't spend XP levels. Singleplayer only."))
					.setSaveConsumer(value -> SkillsConfig.freePurchases = value)
					.build());

			category.addEntry(entryBuilder.startBooleanToggle(Component.literal("Ignore chain order"), SkillsConfig.ignoreChainOrder)
					.setDefaultValue(false)
					.setTooltip(Component.literal("Lets you buy any node without owning the previous one first. Singleplayer only."))
					.setSaveConsumer(value -> SkillsConfig.ignoreChainOrder = value)
					.build());

			category.addEntry(entryBuilder.startBooleanToggle(Component.literal("Show debug overlay"), SkillsConfig.showDebugOverlay)
					.setDefaultValue(false)
					.setTooltip(Component.literal("Shows a status line in the Skills screen for why a click did or didn't purchase something."))
					.setSaveConsumer(value -> SkillsConfig.showDebugOverlay = value)
					.build());

			category.addEntry(entryBuilder.startFloatField(Component.literal("Skills GUI scale"), SkillsConfig.guiScale)
					.setDefaultValue(1.5F)
					.setMin(1.0F)
					.setMax(3.0F)
					.setTooltip(Component.literal("How much bigger the Skills (U key) window is drawn. 1.0 = vanilla size."))
					.setSaveConsumer(value -> SkillsConfig.guiScale = value)
					.build());

			return builder.build();
		};
	}
}
