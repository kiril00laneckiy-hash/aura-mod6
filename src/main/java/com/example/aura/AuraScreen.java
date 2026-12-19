package com.example.aura;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public class AuraScreen extends Screen {

	public AuraScreen() {
		super(Component.literal("Aura Mod 2"));
	}

	@Override
	protected void init() {
		int w = 200;
		int h = 20;
		int x = this.width / 2 - w / 2;
		int y = this.height / 2 - 100;

		this.addRenderableWidget(Button.builder(label("Килаура + автонаводка (R)", AuraClient.killAura), b -> {
			AuraClient.killAura = !AuraClient.killAura;
			b.setMessage(label("Килаура + автонаводка (R)", AuraClient.killAura));
		}).bounds(x, y, w, h).build());

		this.addRenderableWidget(Button.builder(label("Погоня и круг (W)", AuraClient.targetStrafe), b -> {
			AuraClient.targetStrafe = !AuraClient.targetStrafe;
			b.setMessage(label("Погоня и круг (W)", AuraClient.targetStrafe));
		}).bounds(x, y + 25, w, h).build());

		this.addRenderableWidget(Button.builder(label("Криты (прыжок + удар)", AuraClient.crits), b -> {
			AuraClient.crits = !AuraClient.crits;
			b.setMessage(label("Криты (прыжок + удар)", AuraClient.crits));
		}).bounds(x, y + 50, w, h).build());

		this.addRenderableWidget(Button.builder(label("Авто-щит (левая рука)", AuraClient.autoShield), b -> {
			AuraClient.autoShield = !AuraClient.autoShield;
			b.setMessage(label("Авто-щит (левая рука)", AuraClient.autoShield));
		}).bounds(x, y + 75, w, h).build());

		this.addRenderableWidget(Button.builder(label("Авто-топор (сбив щита)", AuraClient.autoAxe), b -> {
			AuraClient.autoAxe = !AuraClient.autoAxe;
			b.setMessage(label("Авто-топор (сбив щита)", AuraClient.autoAxe));
		}).bounds(x, y + 100, w, h).build());

		this.addRenderableWidget(Button.builder(label("Подсветка игроков", AuraClient.highlight), b -> {
			AuraClient.highlight = !AuraClient.highlight;
			b.setMessage(label("Подсветка игроков", AuraClient.highlight));
		}).bounds(x, y + 125, w, h).build());

		this.addRenderableWidget(Button.builder(rangeLabel(), b -> {
			AuraClient.range += 0.5;
			if (AuraClient.range > 6.0) AuraClient.range = 3.0;
			b.setMessage(rangeLabel());
		}).bounds(x, y + 150, w, h).build());

		this.addRenderableWidget(Button.builder(Component.literal("Закрыть"), b -> this.onClose())
				.bounds(x, y + 180, w, h).build());
	}

	private static Component label(String name, boolean on) {
		return Component.literal(name + ": " + (on ? "ВКЛ" : "ВЫКЛ"));
	}

	private static Component rangeLabel() {
		return Component.literal("Дистанция: " + AuraClient.range);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
