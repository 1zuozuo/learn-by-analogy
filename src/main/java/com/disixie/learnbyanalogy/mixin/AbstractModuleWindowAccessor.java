package com.disixie.learnbyanalogy.mixin;

import com.minecolonies.api.colony.buildings.modules.IBuildingModuleView;
import com.minecolonies.core.client.gui.AbstractModuleWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractModuleWindow.class)
public interface AbstractModuleWindowAccessor {
    @Accessor("moduleView")
    IBuildingModuleView learnbyanalogy$getModuleView();
}
