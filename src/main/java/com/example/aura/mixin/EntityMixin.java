package com.example.aura.mixin;

import com.example.aura.AuraClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Makes every other player draw with the glowing outline (visible through walls). */
@Mixin(Entity.class)
public abstract class EntityMixin {

	@Inject(method = "isCurrentlyGlowing", at = @At("HEAD"), cancellable = true)
	private void aura$highlight(CallbackInfoReturnable<Boolean> cir) {
		if (!AuraClient.highlight) return;
		Entity self = (Entity) (Object) this;
		if (self instanceof AbstractClientPlayer && self != Minecraft.getInstance().player) {
			cir.setReturnValue(true);
		}
	}
}
