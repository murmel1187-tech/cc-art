package de.instacart;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.function.Predicate;

public class InstaCart implements ClientModInitializer {
    // Ticks, die der Bogen gespannt wird (20 Ticks = 1 Sekunde, mindestens 3)
    private static final int CHARGE_TICKS = 5;

    private KeyMapping key;
    private int step = -1;      // -1 bereit, 0 spannen, 1 Schiene, 2 Lore
    private int waited;
    private boolean queued;     // Tastendruck waehrend eines Ablaufs merken
    private int charge;
    private float oldPitch, oldYaw;

    @Override
    public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.instacart.run", InputConstants.Type.KEYSYM, InputConstants.KEY_R, KeyMapping.Category.MISC));
        ClientTickEvents.START_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        while (key.consumeClick()) queued = true;
        if (player == null || mc.gameMode == null || !player.isAlive()) {
            if (step >= 0) mc.options.keyUse.setDown(false);
            step = -1;
            queued = false;
            return;
        }

        if (step < 0) {
            if (!queued) return;
            queued = false;
            if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
            // nur starten, wenn alles in der Hotbar liegt
            if (find(player, s -> s.is(Items.BOW)) < 0
                    || find(player, s -> s.is(ItemTags.RAILS)) < 0
                    || find(player, s -> s.is(Items.TNT_MINECART)) < 0) return;
            select(player, s -> s.is(Items.BOW));
            aim(player, hit.getBlockPos().relative(hit.getDirection()));
            mc.options.keyUse.setDown(true);
            step = 0;
            waited = 0;
        } else if (step == 0) {
            waited++;
            // erst loslassen, wenn der Bogen wirklich lange genug gespannt ist
            if (player.isUsingItem() && player.getTicksUsingItem() >= charge + 1) {
                mc.options.keyUse.setDown(false); // Pfeil abschiessen
                step = 1;
            } else if (waited > 20) {             // z.B. keine Pfeile: abbrechen
                mc.options.keyUse.setDown(false);
                restoreView(player);
                step = -1;
            }
        } else if (step == 1) {
            restoreView(player);
            if (select(player, s -> s.is(ItemTags.RAILS))) rightClick(mc);
            step = 2;
        } else {
            if (select(player, s -> s.is(Items.TNT_MINECART))) rightClick(mc);
            step = -1;
        }
    }

    private void restoreView(LocalPlayer player) {
        player.setXRot(oldPitch);
        player.setYRot(oldYaw);
    }

    // zielt so, dass der Pfeil im Bogen dort landet, wo die Lore steht
    private void aim(LocalPlayer player, BlockPos rail) {
        oldPitch = player.getXRot();
        oldYaw = player.getYRot();
        double dx = rail.getX() + 0.5 - player.getX();
        double dz = rail.getZ() + 0.5 - player.getZ();
        double dy = rail.getY() + 0.35 - (player.getEyeY() - 0.1);
        double distance = Math.sqrt(dx * dx + dz * dz);
        float yaw = (float) Math.toDegrees(Math.atan2(dz, dx)) - 90;
        player.setYRot(oldYaw + Mth.wrapDegrees(yaw - oldYaw));

        // immer gleich kurz spannen, nur der Winkel aendert sich
        charge = CHARGE_TICKS;
        double t = (charge + 1) / 20.0;
        double speed = 3 * (t * t + 2 * t) / 3;
        // flachster Winkel zuerst, der hoch genug ankommt
        for (double angle = -70; angle <= 45; angle += 0.25) {
            double vx = speed * Math.cos(Math.toRadians(angle));
            double vy = speed * Math.sin(Math.toRadians(angle));
            double x = 0, y = 0;
            int ticks = 0;
            while (x + vx < distance && ticks < 40) {
                x += vx;
                y += vy;
                vx *= 0.99;
                vy = vy * 0.99 - 0.05;
                ticks++;
            }
            if (ticks < 40 && y + vy * (distance - x) / vx >= dy) {
                player.setXRot((float) -angle);
                return;
            }
        }
    }

    // ein echter Klick auf deine "Benutzen"-Taste
    private static void rightClick(Minecraft mc) {
        KeyMapping.click(KeyBindingHelper.getBoundKeyOf(mc.options.keyUse));
    }

    private static int find(LocalPlayer player, Predicate<ItemStack> test) {
        for (int i = 0; i < 9; i++) {
            if (test.test(player.getInventory().getItem(i))) return i;
        }
        return -1;
    }

    private static boolean select(LocalPlayer player, Predicate<ItemStack> test) {
        int slot = find(player, test);
        if (slot >= 0) player.getInventory().setSelectedSlot(slot);
        return slot >= 0;
    }
}
