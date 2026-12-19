package net.umbra.spearpvp;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.umbra.spearpvp.mixin.MinecraftAccessor;
import net.umbra.spearpvp.mixin.MultiPlayerGameModeAccessor;

/**
 * One lunge = switch to the best Lunge spear, jab in the air, switch back, all inside ONE tick.
 * (The spear is never held across a tick, so the game never resets the attack charge
 * and your own manual hits keep working normally.)
 *
 * Config.delay = number of ticks to wait between two lunges while the key is held.
 * 0 = a lunge every tick.
 *
 * The spear must already be in the hotbar; no empty slot is needed.
 */
public final class SpearLunger {
    private static final int HOTBAR = 9;
    private static final int MIN_FOOD = 6; // Lunge needs at least 6 hunger points

    private static int cooldown;

    private SpearLunger() {}

    public static void reset() {
        cooldown = 0;
    }

    public static void tick(Minecraft mc, boolean want) {
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || mc.gameMode == null || mc.screen != null || p.isDeadOrDying()) {
            cooldown = 0;
            return;
        }

        if (cooldown > 0) {
            cooldown--;
            return;
        }
        if (!want) return;

        if (lungeOnce(mc, p)) {
            cooldown = Config.delay;
        }
    }

    /** @return true if a lunge was performed. */
    private static boolean lungeOnce(Minecraft mc, LocalPlayer p) {
        if (!canLunge(p)) return false;

        Inventory inv = p.getInventory();
        int best = -1;
        int bestLevel = 0;
        for (int i = 0; i < HOTBAR; i++) {
            int lvl = lungeLevel(mc, inv.getItem(i));
            if (lvl > bestLevel) { // ties keep the left-most slot
                bestLevel = lvl;
                best = i;
            }
        }
        if (best < 0) return false;

        int original = inv.getSelectedSlot();
        if (best != original) {
            selectSlot(mc, inv, best);
        }
        try {
            attack(mc);
        } finally {
            if (best != original) {
                selectSlot(mc, inv, original); // always go back, even if the attack threw
            }
        }
        return true;
    }

    /** Selects the slot and tells the server immediately (so switch + jab + switch back share one tick). */
    private static void selectSlot(Minecraft mc, Inventory inv, int slot) {
        inv.setSelectedSlot(slot);
        ((MultiPlayerGameModeAccessor) (Object) mc.gameMode).umbra$syncSelectedSlot();
    }

    /** Runs the game's own left-click action, ignoring the forced delay after an air swing. */
    private static void attack(Minecraft mc) {
        MinecraftAccessor acc = (MinecraftAccessor) (Object) mc;
        acc.umbra$setMissTime(0);
        acc.umbra$startAttack();
    }

    private static boolean canLunge(LocalPlayer p) {
        return p.getFoodData().getFoodLevel() >= MIN_FOOD
                && !p.isInWater()
                && !p.isFallFlying();
    }

    private static int lungeLevel(Minecraft mc, ItemStack stack) {
        if (stack.isEmpty() || mc.level == null) return 0;
        Holder<Enchantment> lunge = mc.level.registryAccess()
                .lookupOrThrow(Registries.ENCHANTMENT)
                .getOrThrow(Enchantments.LUNGE);
        return EnchantmentHelper.getItemEnchantmentLevel(lunge, stack);
    }
}
