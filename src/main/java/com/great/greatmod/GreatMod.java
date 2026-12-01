package com.great.greatmod;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

@Mod(GreatMod.MODID)
public class GreatMod {
    public static final String MODID = "greatmod";

    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, MODID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<Item> BLACK_BLOOD =
            ITEMS.register("black_blood_greatsword", BlackBloodGreatsword::new);

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("great_tab", () ->
            CreativeModeTab.builder()
                    .title(Component.translatable("itemGroup.greatmod"))
                    .icon(() -> new ItemStack(BLACK_BLOOD.get()))
                    .displayItems((params, out) -> out.accept(BLACK_BLOOD.get()))
                    .build());

    public GreatMod() {
        IEventBus bus = FMLJavaModLoadingContext.get().getModEventBus();
        ITEMS.register(bus);
        TABS.register(bus);
        bus.addListener(this::setup);
    }

    private void setup(FMLCommonSetupEvent e) {
        e.enqueueWork(Net::register);
    }
}
