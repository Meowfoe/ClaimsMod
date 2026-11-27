package dev.maddie.chunkclaims;

import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

/** Server config, saved as config/chunkclaims-server.toml. */
public final class ClaimsConfig {

    public static final ModConfigSpec SPEC;

    public static final ModConfigSpec.IntValue MAX_CHUNKS_PER_PLAYER;
    public static final ModConfigSpec.IntValue MAX_CLAIMS_PER_PLAYER;
    public static final ModConfigSpec.IntValue MAX_LOADED_CHUNKS_PER_PLAYER;
    public static final ModConfigSpec.BooleanValue REQUIRE_ADJACENCY;
    public static final ModConfigSpec.BooleanValue OPS_BYPASS_PROTECTION;
    public static final ModConfigSpec.BooleanValue OPS_MANAGE_CLAIMS;
    public static final ModConfigSpec.ConfigValue<List<? extends String>> BLOCKED_DIMENSIONS;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.push("limits");
        MAX_CHUNKS_PER_PLAYER = builder
                .comment("How many chunks each player can claim in total, across all dimensions.")
                .defineInRange("maxChunksPerPlayer", 64, 1, 1_000_000);
        MAX_CLAIMS_PER_PLAYER = builder
                .comment("How many separate claims each player can have. 0 for no limit.")
                .defineInRange("maxClaimsPerPlayer", 0, 0, 10_000);
        MAX_LOADED_CHUNKS_PER_PLAYER = builder
                .comment("How many claimed chunks each player can keep loaded while nobody is around.",
                        "Loaded chunks keep ticking (farms, furnaces, crops), so they cost server",
                        "performance. 0 turns the feature off.")
                .defineInRange("maxLoadedChunksPerPlayer", 8, 0, 256);
        REQUIRE_ADJACENCY = builder
                .comment("If true, after a player's first claim in a dimension, every new chunk",
                        "must touch land they already own there.")
                .define("requireAdjacency", false);
        builder.pop();

        builder.push("rules");
        OPS_BYPASS_PROTECTION = builder
                .comment("If true, operators can use /claims bypass to ignore claim protection.",
                        "Bypass is off until they switch it on and resets when they log out.")
                .define("opsBypassProtection", true);
        OPS_MANAGE_CLAIMS = builder
                .comment("If true, operators can edit, shrink and delete anyone's claim.")
                .define("opsManageClaims", true);
        BLOCKED_DIMENSIONS = builder
                .comment("Dimensions where nobody can claim, e.g. [\"minecraft:the_end\"].")
                .defineListAllowEmpty("blockedDimensions", List.of(), () -> "minecraft:the_end",
                        entry -> entry instanceof String text && ResourceLocation.tryParse(text) != null);
        builder.pop();

        SPEC = builder.build();
    }

    private ClaimsConfig() {
    }

    public static boolean isDimensionBlocked(ResourceKey<Level> dimension) {
        return BLOCKED_DIMENSIONS.get().contains(dimension.location().toString());
    }
}
