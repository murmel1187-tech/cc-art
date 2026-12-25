package de.instacart;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.function.Predicate;

public class InstaCart implements ClientModInitializer {
    // Ticks, die der Bogen gespannt wird (20 Ticks = 1 Sekunde, mindestens 3)
    private static final int CHARGE_TICKS = 4;

    private KeyMapping key;
    private int step = -1;
    private BlockHitResult target;

    @Override
    public void onInitializeClient() {
        key = KeyBindingHelper.registerKeyBinding(
                new KeyMapping("key.instacart.run", InputConstants.Type.KEYSYM, InputConstants.KEY_G, KeyMapping.Category.MISC));
        ClientTickEvents.START_CLIENT_TICK.register(this::tick);
    }

    private void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        boolean pressed = false;
        while (key.consumeClick()) pressed = true;
        if (player == null || mc.gameMode == null) {
            step = -1;
            return;
        }

        if (step < 0) {
            if (!pressed) return;
            if (!(mc.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) return;
            // nur starten, wenn alles in der Hotbar liegt
            if (find(player, s -> s.is(Items.BOW)) < 0
                    || find(player, s -> s.is(ItemTags.RAILS)) < 0
                    || find(player, s -> s.is(Items.TNT_MINECART)) < 0) return;
            target = hit;
            select(player, s -> s.is(Items.BOW));
            mc.options.keyUse.setDown(true);
            step = 0;
            return;
        }

        step++;
        if (step == CHARGE_TICKS + 1) {
            mc.options.keyUse.setDown(false); // Pfeil abschiessen
        } else if (step == CHARGE_TICKS + 2) {
            if (select(player, s -> s.is(ItemTags.RAILS))) {
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND, target);
            }
        } else if (step == CHARGE_TICKS + 3) {
            if (select(player, s -> s.is(Items.TNT_MINECART))) {
                BlockPos rail = target.getBlockPos().relative(target.getDirection());
                mc.gameMode.useItemOn(player, InteractionHand.MAIN_HAND,
                        new BlockHitResult(Vec3.atCenterOf(rail), Direction.UP, rail, false));
            }
            step = -1;
        }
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
