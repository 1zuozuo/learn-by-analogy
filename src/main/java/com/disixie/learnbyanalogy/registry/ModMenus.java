package com.disixie.learnbyanalogy.registry;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.common.extensions.IForgeMenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

public final class ModMenus {
    private static final DeferredRegister<MenuType<?>> MENUS =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, LearnByAnalogyMod.MODID);

    public static final RegistryObject<MenuType<AnalogyTeachingMenu>> ANALOGY_TEACHING = MENUS.register(
            "analogy_teaching",
            () -> IForgeMenuType.create(AnalogyTeachingMenu::fromNetwork)
    );

    private ModMenus() {
    }

    public static void register(IEventBus modBus) {
        MENUS.register(modBus);
    }
}
