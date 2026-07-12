package com.disixie.learnbyanalogy.mixin;

import com.minecolonies.core.colony.buildings.modules.AbstractCraftingBuildingModule;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** Narrow read-only bridge to MineColonies' own private capacity predicate. */
@Mixin(AbstractCraftingBuildingModule.class)
public interface AbstractCraftingBuildingModuleCapacityInvoker {
    @Invoker("hasSpaceForMoreRecipes")
    boolean learnbyanalogy$hasSpaceForMoreRecipes();
}
