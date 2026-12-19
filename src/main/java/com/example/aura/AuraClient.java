package com.example.aura;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import com.mojang.blaze3d.platform.InputConstants;
import org.lwjgl.glfw.GLFW;

public class AuraClient implements ClientModInitializer {

	// ---- settings (toggled in the menu) ----
	/** KillAura + AutoAim are ONE feature. */
	public static boolean killAura = false;
	public static boolean targetStrafe = true;
	public static boolean highlight = true;
	public static boolean autoAxe = true;
	public static boolean crits = true;
	public static boolean autoShield = true;
	public static double range = 4.2;
	/** How far away we look for a target to aim at / chase. */
	public static double followRange = 8.0;
	public static double strafeRadius = 2.6;
	public static double strafeSpeed = 0.26;
	public static int strafeDir = 1; // 1 / -1

	private static KeyMapping menuKey;
	private static KeyMapping toggleKey;
	private static AbstractClientPlayer target;
	private static int flipCooldown = 0;
	private static int critWait = 0;
	private static boolean shieldHeld = false;
	private static int shieldHold = 0;

	// jump state: jump once, wait for the landing, only then jump again
	private static int groundTicks = 0;
	private static int jumpLock = 0;

	// strafe smoothing / self-calibration
	private static long tickCounter = 0;
	private static long lastStrafeTick = -10;
	private static double accelRatio = 1.0;
	private static double lastSetX, lastSetZ, lastPosX, lastPosZ, lastFx, lastFz, lastNominal;
	private static double lastDesX, lastDesZ;

	@Override
	public void onInitializeClient() {
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath("auramod", "main"));
		menuKey = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.auramod.menu", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_RIGHT_SHIFT, category));
		toggleKey = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.auramod.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, category));

		ClientTickEvents.END_CLIENT_TICK.register(this::onTick);
	}

	private void onTick(Minecraft mc) {
		tickCounter++;

		while (menuKey.consumeClick()) {
			if (mc.screen == null) {
				mc.setScreen(new AuraScreen());
			}
		}

		// R = toggle KillAura (with auto-aim)
		while (toggleKey.consumeClick()) {
			killAura = !killAura;
			if (mc.player != null) {
				mc.player.displayClientMessage(
						Component.literal("Килаура + автонаводка: " + (killAura ? "ВКЛ" : "ВЫКЛ")), true);
			}
		}

		if (mc.player == null || mc.level == null || mc.gameMode == null) {
			target = null;
			stopShield(mc);
			return;
		}
		if (!killAura || mc.screen != null) {
			target = null;
			shieldHold = 0;
			stopShield(mc);
			return;
		}

		LocalPlayer p = mc.player;

		// landing tracker for the jump logic
		if (p.onGround()) groundTicks++;
		else groundTicks = 0;
		if (jumpLock > 0) jumpLock--;

		// shield in the left hand: raised BEFORE a hit can land (enemy in reach and looking at us),
		// held a few ticks, then lowered again when there is no threat
		if (threatNear(mc)) {
			shieldHold = 10;
		} else if (shieldHold > 0) {
			shieldHold--;
		}
		updateShield(mc, shieldHold > 0);

		target = findTarget(mc);
		if (target == null) return;
		double dist = p.distanceTo(target);

		// 1) auto-aim (smooth, so the camera does not jerk)
		aimAt(p, target);

		// 2) crits: jump ONCE, wait until we land, then jump again.
		//    Sprint must be off for a crit.
		if (crits) {
			p.setSprinting(false);
			boolean nearEnough = dist <= range + 1.0;
			boolean cooldownAlmostReady = p.getAttackStrengthScale(0.5f) >= 0.5f;
			if (nearEnough && cooldownAlmostReady
					&& p.onGround() && groundTicks >= 2 && jumpLock == 0
					&& !p.isInWater() && !p.onClimbable()) {
				Vec3 m = p.getDeltaMovement();
				p.setDeltaMovement(m.x, 0.42, m.z);
				jumpLock = 6;
			}
		}

		// 3) auto attack when the cooldown is full (axe if the target blocks with a shield)
		if (dist <= range && p.getAttackStrengthScale(0.5f) >= 1.0f) {
			boolean special = p.isInWater() || p.onClimbable();
			boolean canCrit = !p.onGround() && p.getDeltaMovement().y < -0.1 && !special;
			if (!crits || canCrit || special || critWait > 14) {
				// a raised shield (item in use) stops our own hits from landing:
				// lower it for this swing, the held key raises it again on the next tick
				if (p.isUsingItem()) {
					mc.gameMode.releaseUsingItem(p);
				}
				boolean done = false;
				if (autoAxe && target.isBlocking()) {
					done = attackWithAxe(mc);
				}
				if (!done) {
					mc.gameMode.attack(p, target);
					p.swing(InteractionHand.MAIN_HAND);
				}
				critWait = 0;
			} else {
				critWait++;
			}
		}

		// 4) hold W -> chase the target and circle around it
		if (targetStrafe && mc.options.keyUp.isDown()) {
			strafe(mc);
		}
	}

	/** True if some player is close enough to hit us and is looking in our direction. */
	private boolean threatNear(Minecraft mc) {
		LocalPlayer p = mc.player;
		for (AbstractClientPlayer o : mc.level.players()) {
			if (o == p || !o.isAlive() || o.isSpectator()) continue;
			if (p.distanceTo(o) > 4.5) continue;
			Vec3 toMe = p.getEyePosition().subtract(o.getEyePosition());
			if (toMe.lengthSqr() < 1.0E-6) return true;
			double facing = o.getViewVector(1.0f).dot(toMe.normalize());
			if (facing > 0.4) return true;
		}
		return false;
	}

	private void updateShield(Minecraft mc, boolean enemyClose) {
		boolean want = autoShield && enemyClose && mc.player.getOffhandItem().is(Items.SHIELD);
		if (want) {
			mc.options.keyUse.setDown(true);
			shieldHeld = true;
		} else {
			stopShield(mc);
		}
	}

	private void stopShield(Minecraft mc) {
		if (shieldHeld) {
			mc.options.keyUse.setDown(false);
			shieldHeld = false;
		}
	}

	private void aimAt(LocalPlayer p, AbstractClientPlayer t) {
		Vec3 eye = p.getEyePosition();
		Vec3 to = t.getBoundingBox().getCenter();
		double dx = to.x - eye.x;
		double dy = to.y - eye.y;
		double dz = to.z - eye.z;
		double flat = Math.sqrt(dx * dx + dz * dz);

		float wantYaw = (float) (Mth.atan2(dz, dx) * 180.0 / Math.PI) - 90.0f;
		float wantPitch = (float) -(Mth.atan2(dy, flat) * 180.0 / Math.PI);

		float yawDiff = Mth.wrapDegrees(wantYaw - p.getYRot());
		float pitchDiff = wantPitch - p.getXRot();

		float yawStep = Mth.clamp(yawDiff * 0.45f, -30.0f, 30.0f);
		float pitchStep = Mth.clamp(pitchDiff * 0.45f, -20.0f, 20.0f);

		p.setYRot(p.getYRot() + yawStep);
		p.setXRot(Mth.clamp(p.getXRot() + pitchStep, -90.0f, 90.0f));
	}

	/** Swap to an axe from the hotbar, hit, swap back. Returns false if there is no axe. */
	private boolean attackWithAxe(Minecraft mc) {
		LocalPlayer p = mc.player;
		int prev = p.getInventory().getSelectedSlot();
		int axeSlot = -1;
		for (int i = 0; i < 9; i++) {
			if (p.getInventory().getItem(i).is(ItemTags.AXES)) {
				axeSlot = i;
				break;
			}
		}
		if (axeSlot == -1) return false;

		if (axeSlot != prev) {
			p.getInventory().setSelectedSlot(axeSlot);
		}
		mc.gameMode.attack(p, target); // sends the slot change first, then the hit
		p.swing(InteractionHand.MAIN_HAND);
		if (axeSlot != prev) {
			p.getInventory().setSelectedSlot(prev);
		}
		return true;
	}

	private AbstractClientPlayer findTarget(Minecraft mc) {
		AbstractClientPlayer best = null;
		double bestDist = Double.MAX_VALUE;
		for (AbstractClientPlayer p : mc.level.players()) {
			if (p == mc.player || !p.isAlive() || p.isSpectator()) continue;
			double d = mc.player.distanceTo(p);
			if (d <= followRange && d < bestDist) {
				bestDist = d;
				best = p;
			}
		}
		return best;
	}

	/**
	 * Smooth chase + circle strafe.
	 *
	 * Every tick we want to move by a fixed step towards the next point of a circle around the
	 * target (when far away this is simply a chase). Holding W makes vanilla add an acceleration
	 * along the camera direction, so we subtract it from the velocity we set. The size of that
	 * acceleration is measured from what really happened last tick (self-calibration), so the
	 * result stays smooth even if the real value differs from the formula.
	 */
	private void strafe(Minecraft mc) {
		LocalPlayer p = mc.player;
		Vec3 me = p.position();
		Vec3 t = target.position();
		double dx = me.x - t.x;
		double dz = me.z - t.z;
		double dist = Math.sqrt(dx * dx + dz * dz);
		if (dist < 1.0E-4) return;

		boolean consecutive = (lastStrafeTick == tickCounter - 1) && lastNominal > 1.0E-4;

		// ---- calibrate the vanilla W acceleration from the previous tick ----
		if (consecutive && !p.horizontalCollision) {
			double resX = (me.x - lastPosX) - lastSetX;
			double resZ = (me.z - lastPosZ) - lastSetZ;
			double measured = resX * lastFx + resZ * lastFz;
			if (Math.abs(measured) < 0.4) {
				double ratio = Mth.clamp(measured / lastNominal, 0.3, 2.0);
				accelRatio = accelRatio * 0.7 + ratio * 0.3;
			}
		}

		// change direction when we hit a wall
		if (flipCooldown > 0) flipCooldown--;
		if (p.horizontalCollision && flipCooldown == 0) {
			strafeDir = -strafeDir;
			flipCooldown = 12;
		}

		// ---- wanted displacement: next point on the circle ----
		double angle = Mth.atan2(dz, dx);
		double step = strafeDir * (strafeSpeed / strafeRadius);
		double wx = t.x + strafeRadius * Math.cos(angle + step);
		double wz = t.z + strafeRadius * Math.sin(angle + step);

		double mx = wx - me.x;
		double mz = wz - me.z;
		double len = Math.sqrt(mx * mx + mz * mz);
		if (len < 1.0E-6) return;
		mx = mx / len * strafeSpeed;
		mz = mz / len * strafeSpeed;

		// low-pass filter on the wanted displacement -> no sudden direction changes
		if (consecutive) {
			mx = lastDesX * 0.4 + mx * 0.6;
			mz = lastDesZ * 0.4 + mz * 0.6;
		}
		lastDesX = mx;
		lastDesZ = mz;

		// ---- cancel the vanilla acceleration that W adds along the camera direction ----
		double nominal = p.onGround()
				? p.getSpeed() * 0.98
				: 0.02 * (p.isSprinting() ? 1.3 : 1.0) * 0.98;
		if (p.isUsingItem()) nominal *= 0.2;
		double accel = nominal * accelRatio;

		double yawRad = Math.toRadians(p.getYRot());
		double fx = -Math.sin(yawRad);
		double fz = Math.cos(yawRad);
		double setX = mx - accel * fx;
		double setZ = mz - accel * fz;

		Vec3 old = p.getDeltaMovement();
		p.setDeltaMovement(setX, old.y, setZ);

		// remember for the next tick's calibration
		lastSetX = setX;
		lastSetZ = setZ;
		lastPosX = me.x;
		lastPosZ = me.z;
		lastFx = fx;
		lastFz = fz;
		lastNominal = nominal;
		lastStrafeTick = tickCounter;
	}
}
