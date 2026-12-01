package com.great.greatmod;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;

/** Espadon Sangre Negra: indestructible, una de las Tres Grandes Espadas. */
public class BlackBloodGreatsword extends SwordItem {

    public static final Tier TIER = new Tier() {
        @Override public int getUses() { return 0; }                 // indestructible
        @Override public float getSpeed() { return 12.0F; }
        @Override public float getAttackDamageBonus() { return 12.0F; }
        public int getLevel() { return 4; }
        @Override public int getEnchantmentValue() { return 30; }
        @Override public Ingredient getRepairIngredient() { return Ingredient.EMPTY; }
    };

    public BlackBloodGreatsword() {
        super(TIER, 6, -2.0F, new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC));
    }

    @Override
    public boolean isFoil(ItemStack stack) {
        return true;
    }
}
