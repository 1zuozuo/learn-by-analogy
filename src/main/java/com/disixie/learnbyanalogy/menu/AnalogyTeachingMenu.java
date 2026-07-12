package com.disixie.learnbyanalogy.menu;

import com.disixie.learnbyanalogy.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

public class AnalogyTeachingMenu extends AbstractContainerMenu {
    private final int colonyId;
    private final ResourceLocation dimensionId;
    private final BlockPos buildingPos;
    private final int moduleRuntimeId;
    private final String moduleKey;

    public AnalogyTeachingMenu(
            int containerId,
            int colonyId,
            ResourceLocation dimensionId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey
    ) {
        super(ModMenus.ANALOGY_TEACHING.get(), containerId);
        this.colonyId = colonyId;
        this.dimensionId = dimensionId;
        this.buildingPos = buildingPos;
        this.moduleRuntimeId = moduleRuntimeId;
        this.moduleKey = moduleKey;
    }

    public static AnalogyTeachingMenu fromNetwork(int containerId, Inventory inventory, FriendlyByteBuf buffer) {
        return new AnalogyTeachingMenu(
                containerId,
                buffer.readInt(),
                buffer.readResourceLocation(),
                buffer.readBlockPos(),
                buffer.readInt(),
                buffer.readUtf(256)
        );
    }

    public static void writeContext(
            FriendlyByteBuf buffer,
            int colonyId,
            ResourceLocation dimensionId,
            BlockPos buildingPos,
            int moduleRuntimeId,
            String moduleKey
    ) {
        buffer.writeInt(colonyId);
        buffer.writeResourceLocation(dimensionId);
        buffer.writeBlockPos(buildingPos);
        buffer.writeInt(moduleRuntimeId);
        buffer.writeUtf(moduleKey, 256);
    }

    @Override
    public boolean stillValid(Player player) {
        return true;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        return ItemStack.EMPTY;
    }

    public int getColonyId() {
        return colonyId;
    }

    public ResourceLocation getDimensionId() {
        return dimensionId;
    }

    public BlockPos getBuildingPos() {
        return buildingPos;
    }

    public int getModuleRuntimeId() {
        return moduleRuntimeId;
    }

    public String getModuleKey() {
        return moduleKey;
    }
}
