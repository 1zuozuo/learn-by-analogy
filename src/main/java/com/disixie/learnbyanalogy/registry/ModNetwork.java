package com.disixie.learnbyanalogy.registry;

import com.disixie.learnbyanalogy.LearnByAnalogyMod;
import com.disixie.learnbyanalogy.network.OpenAnalogyTeachingFromBuildingPacket;
import com.disixie.learnbyanalogy.network.ButtonEligibilityRequestPacket;
import com.disixie.learnbyanalogy.network.ButtonEligibilityResponsePacket;
import com.disixie.learnbyanalogy.network.LearnedRecipeListRequestPacket;
import com.disixie.learnbyanalogy.network.LearnedRecipeListResponsePacket;
import com.disixie.learnbyanalogy.network.LearnedRecipeDetailRequestPacket;
import com.disixie.learnbyanalogy.network.LearnedRecipeDetailResponsePacket;
import com.disixie.learnbyanalogy.network.RecipeListResponsePacket;
import com.disixie.learnbyanalogy.network.RecipeSearchRequestPacket;
import com.disixie.learnbyanalogy.network.TeachRecipePacket;
import com.disixie.learnbyanalogy.network.OriginalRecipeListPreviewRequestPacket;
import com.disixie.learnbyanalogy.network.OriginalRecipeListPreviewResponsePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.Optional;

public final class ModNetwork {
    // Round 50.2 adds server-authoritative display-only linked-cycle metadata to the detail response wire format.
    private static final String PROTOCOL_VERSION = "6";

    public static String protocolVersion() {
        return PROTOCOL_VERSION;
    }

    public static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(LearnByAnalogyMod.MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );

    private ModNetwork() {
    }

    public static void register() {
        int id = 0;
        CHANNEL.registerMessage(
                id++,
                RecipeSearchRequestPacket.class,
                RecipeSearchRequestPacket::encode,
                RecipeSearchRequestPacket::decode,
                RecipeSearchRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                id++,
                RecipeListResponsePacket.class,
                RecipeListResponsePacket::encode,
                RecipeListResponsePacket::decode,
                RecipeListResponsePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                TeachRecipePacket.class,
                TeachRecipePacket::encode,
                TeachRecipePacket::decode,
                TeachRecipePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                id++,
                OpenAnalogyTeachingFromBuildingPacket.class,
                OpenAnalogyTeachingFromBuildingPacket::encode,
                OpenAnalogyTeachingFromBuildingPacket::decode,
                OpenAnalogyTeachingFromBuildingPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                id++,
                LearnedRecipeListRequestPacket.class,
                LearnedRecipeListRequestPacket::encode,
                LearnedRecipeListRequestPacket::decode,
                LearnedRecipeListRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                id++,
                LearnedRecipeListResponsePacket.class,
                LearnedRecipeListResponsePacket::encode,
                LearnedRecipeListResponsePacket::decode,
                LearnedRecipeListResponsePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                LearnedRecipeDetailRequestPacket.class,
                LearnedRecipeDetailRequestPacket::encode,
                LearnedRecipeDetailRequestPacket::decode,
                LearnedRecipeDetailRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                id++,
                LearnedRecipeDetailResponsePacket.class,
                LearnedRecipeDetailResponsePacket::encode,
                LearnedRecipeDetailResponsePacket::decode,
                LearnedRecipeDetailResponsePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(
                id++,
                ButtonEligibilityRequestPacket.class,
                ButtonEligibilityRequestPacket::encode,
                ButtonEligibilityRequestPacket::decode,
                ButtonEligibilityRequestPacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_SERVER)
        );
        CHANNEL.registerMessage(
                id++,
                ButtonEligibilityResponsePacket.class,
                ButtonEligibilityResponsePacket::encode,
                ButtonEligibilityResponsePacket::decode,
                ButtonEligibilityResponsePacket::handle,
                Optional.of(NetworkDirection.PLAY_TO_CLIENT)
        );
        CHANNEL.registerMessage(id++, OriginalRecipeListPreviewRequestPacket.class,
                OriginalRecipeListPreviewRequestPacket::encode, OriginalRecipeListPreviewRequestPacket::decode,
                OriginalRecipeListPreviewRequestPacket::handle, Optional.of(NetworkDirection.PLAY_TO_SERVER));
        CHANNEL.registerMessage(id, OriginalRecipeListPreviewResponsePacket.class,
                OriginalRecipeListPreviewResponsePacket::encode, OriginalRecipeListPreviewResponsePacket::decode,
                OriginalRecipeListPreviewResponsePacket::handle, Optional.of(NetworkDirection.PLAY_TO_CLIENT));
    }
}
