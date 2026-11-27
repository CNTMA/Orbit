package com.orbitdlc.client.cosmetics;

import com.orbitdlc.OrbitDLC;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class SwordCosmetics {
    public static final String CATEGORY = "Swords";

    private SwordCosmetics() {}

    public static Identifier replacement(ItemStack stack) {
        if (!stack.is(ItemTags.SWORDS)) return null;
        var sword = Cosmetics.equippedIn(CATEGORY);
        return sword == null ? null : OrbitDLC.id(sword.id());
    }

    public static ItemStack preview(Cosmetics.Entry entry) {
        var stack = new ItemStack(Items.DIAMOND_SWORD);
        stack.set(DataComponents.ITEM_MODEL, OrbitDLC.id(entry.id()));
        return stack;
    }
}