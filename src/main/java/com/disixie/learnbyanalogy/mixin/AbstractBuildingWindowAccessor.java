package com.disixie.learnbyanalogy.mixin;

import com.minecolonies.api.colony.buildings.views.IBuildingView;
import com.minecolonies.core.client.gui.AbstractBuildingWindow;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(AbstractBuildingWindow.class)
public interface AbstractBuildingWindowAccessor {
    @Accessor("buildingView")
    IBuildingView learnbyanalogy$getBuildingView();
}
