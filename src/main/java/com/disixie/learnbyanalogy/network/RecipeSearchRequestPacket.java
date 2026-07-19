package com.disixie.learnbyanalogy.network;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.menu.AnalogyTeachingMenu;
import com.disixie.learnbyanalogy.registry.ModNetwork;
import com.disixie.learnbyanalogy.service.AnalogyTeachingEntryService;
import com.disixie.learnbyanalogy.service.RecipeSearchRequestScheduler;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

public record RecipeSearchRequestPacket(int containerId, long requestId, int page, int pageSize, String searchText) {
    private static final String LOG_PREFIX = "[LearnByAnalogy][RecipeSearch]";
    private static final int MAX_PAGE_SIZE = 20;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_SEARCH_LENGTH = 128;

    public RecipeSearchRequestPacket {
        page = Math.max(0, page);
        pageSize = clampPageSize(pageSize);
        searchText = clampSearchText(searchText);
    }

    public static void encode(RecipeSearchRequestPacket packet, FriendlyByteBuf buffer) {
        buffer.writeInt(packet.containerId);
        buffer.writeLong(packet.requestId);
        buffer.writeInt(packet.page);
        buffer.writeInt(packet.pageSize);
        buffer.writeUtf(packet.searchText, MAX_SEARCH_LENGTH);
    }

    public static RecipeSearchRequestPacket decode(FriendlyByteBuf buffer) {
        return new RecipeSearchRequestPacket(
                buffer.readInt(),
                buffer.readLong(),
                buffer.readInt(),
                buffer.readInt(),
                buffer.readUtf(MAX_SEARCH_LENGTH)
        );
    }

    public static void handle(RecipeSearchRequestPacket packet, Supplier<NetworkEvent.Context> context) {
        NetworkEvent.Context ctx = context.get();
        ctx.enqueueWork(() -> {
            ServerPlayer sender = ctx.getSender();
            if (sender == null
                    || !(sender.containerMenu instanceof AnalogyTeachingMenu)
                    || sender.containerMenu.containerId != packet.containerId()) {
                return;
            }

            RecipeSearchRequestScheduler.submit(sender, packet);
        });
        ctx.setPacketHandled(true);
    }

    public static boolean executeScheduled(ServerPlayer sender, RecipeSearchRequestPacket packet, boolean delayed) {
        if (!(sender.containerMenu instanceof AnalogyTeachingMenu)
                || sender.containerMenu.containerId != packet.containerId()) {
            return false;
        }

        AnalogyTeachingEntryService.ValidationResult validation =
                AnalogyTeachingEntryService.validateOpenMenuContext(sender, packet.containerId());
        if (!validation.valid()) {
            if (!delayed) {
                if (!"context_unloaded".equals(validation.reason())) {
                    LearnByAnalogyMod.LOGGER.info(
                            "[LearnByAnalogy][ReleaseBoundary] search_context_rejected reason={} page={} pageSize={}",
                            validation.reason(), packet.page(), packet.pageSize());
                }
                sender.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                        "message.learnbyanalogy.search_unavailable", localizedReason(validation.reason())), true);
            }
            return false;
        }

        RecipeListResponsePacket response = buildResponse(sender, packet);
        ModNetwork.CHANNEL.send(PacketDistributor.PLAYER.with(() -> sender), response);
        return true;
    }

    private static net.minecraft.network.chat.Component localizedReason(String reason) {
        return switch (reason) {
            case "context_invalid" -> net.minecraft.network.chat.Component.translatable("message.learnbyanalogy.reason.context_invalid");
            case "context_unloaded" -> net.minecraft.network.chat.Component.translatable("message.learnbyanalogy.reason.context_invalid");
            case "missing_research" -> net.minecraft.network.chat.Component.translatable("message.learnbyanalogy.reason.missing_research");
            case "missing_permission" -> net.minecraft.network.chat.Component.translatable("message.learnbyanalogy.reason.missing_permission");
            case "module_invalid" -> net.minecraft.network.chat.Component.translatable("message.learnbyanalogy.reason.module_invalid");
            default -> net.minecraft.network.chat.Component.translatable("message.learnbyanalogy.reason.default", reason);
        };
    }

    private static RecipeListResponsePacket buildResponse(ServerPlayer sender, RecipeSearchRequestPacket packet) {
        List<RecipeListResponsePacket.Entry> matched = sender.server.getRecipeManager()
                .getAllRecipesFor(RecipeType.CRAFTING)
                .stream()
                .sorted(Comparator.comparing(recipe -> recipe.getId().toString()))
                .map(recipe -> toEntry(sender, recipe))
                .filter(entry -> entry != null && matches(entry, packet.searchText()))
                .toList();

        int total = matched.size();
        int maximumPage = total == 0 ? 0 : (total - 1) / packet.pageSize();
        int actualPage = Math.min(packet.page(), maximumPage);
        long fromIndexLong = (long) actualPage * packet.pageSize();
        long toIndexLong = Math.min((long) total, fromIndexLong + packet.pageSize());
        int fromIndex = (int) fromIndexLong;
        int toIndex = (int) toIndexLong;
        List<RecipeListResponsePacket.Entry> pageEntries = new ArrayList<>(matched.subList(fromIndex, toIndex));
        boolean hasPrevious = actualPage > 0;
        boolean hasNext = toIndex < total;

        LearnByAnalogyMod.LOGGER.info("{} query=\"{}\" page={} pageSize={} matchedCount={} returnedCount={}",
                LOG_PREFIX,
                packet.searchText(),
                actualPage,
                packet.pageSize(),
                total,
                pageEntries.size());

        return new RecipeListResponsePacket(packet.containerId(), packet.requestId(), actualPage, packet.pageSize(), total,
                hasPrevious, hasNext, pageEntries);
    }

    private static RecipeListResponsePacket.Entry toEntry(ServerPlayer sender, CraftingRecipe recipe) {
        if (recipe.isSpecial()) {
            return null;
        }

        ItemStack output = recipe.getResultItem(sender.level().registryAccess());
        if (output.isEmpty() || output.is(Items.AIR)) {
            return null;
        }

        ResourceLocation itemId = ForgeRegistries.ITEMS.getKey(output.getItem());
        if (itemId == null) {
            return null;
        }

        return new RecipeListResponsePacket.Entry(
                recipe.getId().toString(),
                itemId.toString(),
                output.getHoverName().getString(),
                output.getCount()
        );
    }

    private static boolean matches(RecipeListResponsePacket.Entry entry, String searchText) {
        if (searchText.isBlank()) {
            return true;
        }

        String needle = searchText.toLowerCase(Locale.ROOT);
        String recipePath = new ResourceLocation(entry.recipeId()).getPath().toLowerCase(Locale.ROOT);
        return entry.recipeId().toLowerCase(Locale.ROOT).contains(needle)
                || recipePath.contains(needle)
                || entry.outputItemId().toLowerCase(Locale.ROOT).contains(needle)
                || entry.outputDisplayName().toLowerCase(Locale.ROOT).contains(needle);
    }

    private static int clampPageSize(int pageSize) {
        if (pageSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }

    private static String clampSearchText(String searchText) {
        if (searchText == null) {
            return "";
        }
        String trimmed = searchText.trim();
        if (trimmed.length() <= MAX_SEARCH_LENGTH) {
            return trimmed;
        }
        return trimmed.substring(0, MAX_SEARCH_LENGTH);
    }
}
