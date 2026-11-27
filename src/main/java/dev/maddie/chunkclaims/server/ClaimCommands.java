package dev.maddie.chunkclaims.server;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import dev.maddie.chunkclaims.ClaimsConfig;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimMember;
import dev.maddie.chunkclaims.claim.ClaimStore;
import dev.maddie.chunkclaims.claim.TrustLevel;
import dev.maddie.chunkclaims.net.payload.OpenClaimsScreenPayload;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

public final class ClaimCommands {

    private ClaimCommands() {
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("claim").executes(context -> claimHere(context.getSource())));
        dispatcher.register(Commands.literal("unclaim").executes(context -> unclaimHere(context.getSource())));
        dispatcher.register(claimsCommand());
    }

    private static LiteralArgumentBuilder<CommandSourceStack> claimsCommand() {
        return Commands.literal("claims")
                .executes(context -> openScreen(context.getSource()))
                .then(Commands.literal("here").executes(context -> describeHere(context.getSource())))
                .then(Commands.literal("list").executes(context -> listClaims(context.getSource())))
                .then(Commands.literal("load").executes(context -> setLoaded(context.getSource(), true)))
                .then(Commands.literal("unload").executes(context -> setLoaded(context.getSource(), false)))
                .then(Commands.literal("trust")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .suggests((context, builder) -> SharedSuggestionProvider.suggest(
                                        context.getSource().getOnlinePlayerNames(), builder))
                                .executes(context -> trust(context, TrustLevel.BUILD))
                                .then(Commands.literal("access").executes(context -> trust(context, TrustLevel.ACCESS)))
                                .then(Commands.literal("build").executes(context -> trust(context, TrustLevel.BUILD)))
                                .then(Commands.literal("manage").executes(context -> trust(context, TrustLevel.MANAGE)))))
                .then(Commands.literal("untrust")
                        .then(Commands.argument("player", StringArgumentType.word())
                                .executes(ClaimCommands::untrust)))
                .then(Commands.literal("bypass")
                        .requires(source -> source.hasPermission(2))
                        .executes(context -> toggleBypass(context.getSource())));
    }

    private static int claimHere(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return report(source, ClaimManager.claim(source.getServer(), player, player.level().dimension(),
                player.chunkPosition(), null));
    }

    private static int unclaimHere(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return report(source, ClaimManager.unclaim(source.getServer(), player, player.level().dimension(), player.chunkPosition()));
    }

    private static int openScreen(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimSync.sendFullSync(player);
        PacketDistributor.sendToPlayer(player, OpenClaimsScreenPayload.INSTANCE);
        return 1;
    }

    private static int describeHere(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ChunkPos pos = player.chunkPosition();
        Claim claim = claimUnder(player);
        if (claim == null) {
            source.sendSuccess(() -> Component.translatable("message.chunkclaims.here_free", pos.x, pos.z), false);
            return 0;
        }
        TrustLevel trust = claim.trustOf(player.getUUID());
        Component yourAccess = claim.isOwner(player.getUUID())
                ? Component.translatable("message.chunkclaims.here_yours")
                : trust == null
                        ? Component.translatable("message.chunkclaims.here_visitor")
                        : Component.translatable("message.chunkclaims.here_member", trust.displayName());
        source.sendSuccess(() -> Component.translatable("message.chunkclaims.here_claimed",
                        coloured(claim), claim.getOwnerName(), claim.getChunkCount())
                .append(" ").append(yourAccess.copy().withStyle(ChatFormatting.GRAY)), false);
        return 1;
    }

    private static int listClaims(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        ClaimStore store = ClaimStore.get(source.getServer());
        List<Claim> claims = store.getClaimsOf(player.getUUID());
        if (claims.isEmpty()) {
            source.sendSuccess(() -> Component.translatable("message.chunkclaims.list_empty"), false);
            return 0;
        }

        int used = store.countChunks(player.getUUID());
        source.sendSuccess(() -> Component.translatable("message.chunkclaims.list_header",
                used, ClaimsConfig.MAX_CHUNKS_PER_PLAYER.get()), false);
        for (Claim claim : claims) {
            ChunkPos anchor = claim.anchorChunk();
            source.sendSuccess(() -> Component.literal(" - ")
                    .append(coloured(claim))
                    .append(Component.translatable("message.chunkclaims.list_entry",
                                    claim.getChunkCount(), anchor.getMiddleBlockX(), anchor.getMiddleBlockZ(),
                                    claim.getDimension().location().toString())
                            .withStyle(ChatFormatting.GRAY)), false);
        }
        int loadedLimit = ClaimsConfig.MAX_LOADED_CHUNKS_PER_PLAYER.get();
        if (loadedLimit > 0) {
            source.sendSuccess(() -> Component.translatable("message.chunkclaims.list_loaded",
                    store.countLoadedChunks(player.getUUID()), loadedLimit), false);
        }
        return claims.size();
    }

    private static int setLoaded(CommandSourceStack source, boolean loaded) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        return report(source, ClaimManager.setChunkLoaded(source.getServer(), player, player.level().dimension(),
                player.chunkPosition(), loaded));
    }

    private static int trust(CommandContext<CommandSourceStack> context, TrustLevel level) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        Claim claim = claimUnder(player);
        if (claim == null) {
            source.sendFailure(Component.translatable("message.chunkclaims.stand_in_claim"));
            return 0;
        }
        String name = StringArgumentType.getString(context, "player");
        ClaimManager.addMember(source.getServer(), player, claim.getId(), name, level, result -> report(source, result));
        return 1;
    }

    private static int untrust(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        CommandSourceStack source = context.getSource();
        ServerPlayer player = source.getPlayerOrException();
        Claim claim = claimUnder(player);
        if (claim == null) {
            source.sendFailure(Component.translatable("message.chunkclaims.stand_in_claim"));
            return 0;
        }
        String name = StringArgumentType.getString(context, "player");
        ClaimMember member = claim.getMembers().values().stream()
                .filter(candidate -> candidate.name().equalsIgnoreCase(name))
                .findFirst()
                .orElse(null);
        if (member == null) {
            source.sendFailure(Component.translatable("message.chunkclaims.not_a_member"));
            return 0;
        }
        return report(source, ClaimManager.removeMember(source.getServer(), player, claim.getId(), member.id()));
    }

    private static int toggleBypass(CommandSourceStack source) throws CommandSyntaxException {
        ServerPlayer player = source.getPlayerOrException();
        if (!ClaimsConfig.OPS_BYPASS_PROTECTION.get()) {
            source.sendFailure(Component.translatable("message.chunkclaims.bypass_disabled"));
            return 0;
        }
        boolean on = ClaimManager.toggleBypass(player);
        source.sendSuccess(() -> Component.translatable(on ? "message.chunkclaims.bypass_on" : "message.chunkclaims.bypass_off")
                .withStyle(on ? ChatFormatting.GOLD : ChatFormatting.GRAY), false);
        return 1;
    }

    private static Claim claimUnder(ServerPlayer player) {
        return ClaimStore.get(player.server).getClaimAt(player.level().dimension(), player.chunkPosition().toLong());
    }

    private static Component coloured(Claim claim) {
        return Component.literal(claim.getName()).withStyle(style -> style.withColor(claim.getColor()));
    }

    private static int report(CommandSourceStack source, ClaimResult result) {
        if (result.success()) {
            source.sendSuccess(() -> result.message().copy().withStyle(ChatFormatting.GREEN), false);
            return 1;
        }
        source.sendFailure(result.message());
        return 0;
    }
}
