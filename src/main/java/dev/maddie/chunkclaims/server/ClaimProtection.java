package dev.maddie.chunkclaims.server;

import dev.maddie.chunkclaims.ChunkClaims;
import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.claim.ClaimFlag;
import dev.maddie.chunkclaims.claim.ClaimStore;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.ContainerEntity;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.UseAnim;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Enforces claim flags. Unclaimed land is left alone. Everything here is server side; the
 * client may briefly show a cancelled action until the server corrects it.
 */
@EventBusSubscriber(modid = ChunkClaims.MOD_ID)
public final class ClaimProtection {

    private static final long WARNING_COOLDOWN_MS = 1500L;
    private static final Map<UUID, Long> LAST_WARNING = new HashMap<>();
    // Waystones' own block tags, so this works without depending on the mod.
    private static final List<TagKey<Block>> WAYSTONE_TAGS = Stream.of("waystones", "sharestones", "portstones")
            .map(name -> TagKey.create(Registries.BLOCK, ResourceLocation.fromNamespaceAndPath("waystones", name)))
            .toList();

    private ClaimProtection() {
    }

    public static void forgetPlayer(UUID player) {
        LAST_WARNING.remove(player);
    }

    // Blocks

    @SubscribeEvent
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (denyPlayer(event.getLevel(), event.getPos(), event.getPlayer(), ClaimFlag.BUILD)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onLeftClickBlock(PlayerInteractEvent.LeftClickBlock event) {
        if (denyPlayer(event.getLevel(), event.getPos(), event.getEntity(), ClaimFlag.BUILD)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        Entity entity = event.getEntity();
        if (entity instanceof Player player) {
            if (denyPlayer(event.getLevel(), event.getPos(), player, ClaimFlag.BUILD)) {
                event.setCanceled(true);
            }
        } else if (isGriefer(entity) && denyRule(event.getLevel(), event.getPos(), ClaimFlag.MOB_GRIEFING)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onFarmlandTrample(BlockEvent.FarmlandTrampleEvent event) {
        Entity entity = event.getEntity();
        // Someone riding a horse over crops is still them trampling it.
        Player rider = entity.getControllingPassenger() instanceof Player passenger ? passenger : null;
        Player player = entity instanceof Player self ? self : rider;
        if (player != null) {
            if (denyPlayer(event.getLevel(), event.getPos(), player, ClaimFlag.BUILD)) {
                event.setCanceled(true);
            }
        } else if (isGriefer(entity) && denyRule(event.getLevel(), event.getPos(), ClaimFlag.MOB_GRIEFING)) {
            event.setCanceled(true);
        }
    }

    /**
     * Right-clicking a block can use the block (open a chest), use the held item on it
     * (place a block, till dirt), or both. Each half is checked on its own so that eating or
     * drinking while looking at someone's wall still works.
     */
    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        Claim claim = claimAt(level, event.getPos());
        if (claim == null || level.isClientSide()) {
            return;
        }
        if (isWaystone(level.getBlockState(event.getPos()))) {
            return;
        }
        Player player = event.getEntity();
        ItemStack held = event.getItemStack();

        ClaimFlag blockFlag = isContainer(level, event.getPos()) ? ClaimFlag.CONTAINERS : ClaimFlag.INTERACT;
        boolean blockDenied = !allows(claim, player, blockFlag);
        if (blockDenied) {
            event.setUseBlock(TriState.FALSE);
        }

        // Items with a use animation (food, potions, bows, shields) act on the player, not
        // the block.
        boolean itemDenied = !held.isEmpty() && held.getUseAnimation() == UseAnim.NONE
                && !allows(claim, player, ClaimFlag.BUILD);
        if (itemDenied) {
            event.setUseItem(TriState.FALSE);
        }

        if (itemDenied) {
            warn(player, claim, ClaimFlag.BUILD);
        } else if (blockDenied) {
            warn(player, claim, blockFlag);
        }
    }

    /** Buckets work by ray trace from {@code use}, so they never go through the block checks. */
    @SubscribeEvent
    public static void onRightClickItem(PlayerInteractEvent.RightClickItem event) {
        Level level = event.getLevel();
        Player player = event.getEntity();
        if (level.isClientSide() || !(event.getItemStack().getItem() instanceof BucketItem bucket)) {
            return;
        }
        ClipContext.Fluid fluidMode = bucket.content == Fluids.EMPTY ? ClipContext.Fluid.SOURCE_ONLY : ClipContext.Fluid.NONE;
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
        HitResult hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, fluidMode, player));
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            return;
        }

        BlockPos target = blockHit.getBlockPos();
        BlockPos beside = target.relative(blockHit.getDirection());
        for (BlockPos pos : new BlockPos[] {target, beside}) {
            Claim claim = claimAt(level, pos);
            if (claim != null && !allows(claim, player, ClaimFlag.BUILD)) {
                event.setCanceled(true);
                event.setCancellationResult(InteractionResult.FAIL);
                warn(player, claim, ClaimFlag.BUILD);
                if (player instanceof ServerPlayer serverPlayer) {
                    // The client has already predicted the bucket emptying or filling.
                    serverPlayer.connection.send(new ClientboundBlockUpdatePacket(level, target));
                    serverPlayer.connection.send(new ClientboundBlockUpdatePacket(level, beside));
                    serverPlayer.containerMenu.sendAllDataToRemote();
                }
                return;
            }
        }
    }

    /**
     * Waystones, sharestones and portstones can be activated and used by anyone, in any claim.
     * They hold items, so they'd otherwise count as containers. Held items are let through
     * too, for attuning shards and binding scrolls; placing a block against one is still
     * checked by the place event. Warp plates are left out since their shard can be taken.
     * Breaking them is still protected.
     */
    private static boolean isWaystone(BlockState state) {
        for (TagKey<Block> tag : WAYSTONE_TAGS) {
            if (state.is(tag)) {
                return true;
            }
        }
        return false;
    }

    /** Anything that stores items, vanilla or modded. Crafting tables and the like are just interaction. */
    private static boolean isContainer(Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Container
                || level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null) != null;
    }

    // Entities

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (denyPlayer(event.getLevel(), event.getTarget().blockPosition(), event.getEntity(), interactFlag(event.getTarget()))) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (denyPlayer(event.getLevel(), event.getTarget().blockPosition(), event.getEntity(), interactFlag(event.getTarget()))) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.FAIL);
        }
    }

    /** Chest boats, chest minecarts and armour stands hold items, so they count as containers. */
    private static ClaimFlag interactFlag(Entity target) {
        return target instanceof ContainerEntity || target instanceof ArmorStand ? ClaimFlag.CONTAINERS : ClaimFlag.INTERACT;
    }

    @SubscribeEvent
    public static void onAttackEntity(AttackEntityEvent event) {
        Player attacker = event.getEntity();
        Entity target = event.getTarget();
        if (attacker.level().isClientSide()) {
            return;
        }
        if (target instanceof Player victim) {
            if (blocksPvp(attacker, victim)) {
                event.setCanceled(true);
            }
        } else if (!(target instanceof Enemy)
                && denyPlayer(target.level(), target.blockPosition(), attacker, ClaimFlag.ENTITY_DAMAGE)) {
            event.setCanceled(true);
        }
    }

    /** Arrows, tridents, splash potions and anything else that doesn't go through a melee attack. */
    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !(event.getSource().getEntity() instanceof Player attacker) || attacker == victim) {
            return;
        }
        if (victim instanceof Player victimPlayer) {
            if (blocksPvp(attacker, victimPlayer)) {
                event.setCanceled(true);
            }
        } else if (!(victim instanceof Enemy)
                && denyPlayer(victim.level(), victim.blockPosition(), attacker, ClaimFlag.ENTITY_DAMAGE)) {
            event.setCanceled(true);
        }
    }

    /** PvP needs both players to be somewhere it's on, so nobody can fire out of a safe claim. */
    private static boolean blocksPvp(Player attacker, Player victim) {
        for (Player side : new Player[] {victim, attacker}) {
            Claim claim = claimAt(side.level(), side.blockPosition());
            if (claim != null && !claim.isAllowed(ClaimFlag.PVP)) {
                warn(attacker, claim, ClaimFlag.PVP);
                return true;
            }
        }
        return false;
    }

    // World

    @SubscribeEvent
    public static void onExplosion(ExplosionEvent.Detonate event) {
        Level level = event.getLevel();
        ClaimStore store = store(level);
        if (store == null) {
            return;
        }
        event.getAffectedBlocks().removeIf(pos -> protects(store.getClaimAt(level.dimension(), pos), ClaimFlag.EXPLOSIONS));
        // Players and hostile mobs still get hurt; it's the build and the animals that are protected.
        event.getAffectedEntities().removeIf(entity -> !(entity instanceof Player) && !(entity instanceof Enemy)
                && protects(store.getClaimAt(level.dimension(), entity.blockPosition()), ClaimFlag.EXPLOSIONS));
    }

    @SubscribeEvent
    public static void onMobGriefing(EntityMobGriefingEvent event) {
        Entity entity = event.getEntity();
        if (isGriefer(entity) && denyRule(entity.level(), entity.blockPosition(), ClaimFlag.MOB_GRIEFING)) {
            event.setCanGrief(false);
        }
    }

    /**
     * Only hostile mobs count. The same game rule also drives villagers farming, allays and
     * piglins picking up items, and snow golem trails, and those are usually the owner's own.
     */
    private static boolean isGriefer(@Nullable Entity entity) {
        return entity instanceof Enemy && !(entity instanceof AbstractPiglin);
    }

    /** Pistons may move blocks within their own claim and through unclaimed land, but not across into a protected claim. */
    @SubscribeEvent
    public static void onPiston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof Level level)) {
            return;
        }
        ClaimStore store = store(level);
        PistonStructureResolver structure = event.getStructureHelper();
        if (store == null || structure == null || !structure.resolve()) {
            return;
        }
        Claim pistonClaim = store.getClaimAt(level.dimension(), event.getPos());
        for (BlockPos moved : structure.getToPush()) {
            if (crossesInto(store, level, moved, pistonClaim)
                    || crossesInto(store, level, moved.relative(structure.getPushDirection()), pistonClaim)) {
                event.setCanceled(true);
                return;
            }
        }
        for (BlockPos destroyed : structure.getToDestroy()) {
            if (crossesInto(store, level, destroyed, pistonClaim)) {
                event.setCanceled(true);
                return;
            }
        }
    }

    private static boolean crossesInto(ClaimStore store, Level level, BlockPos pos, @Nullable Claim pistonClaim) {
        Claim claim = store.getClaimAt(level.dimension(), pos);
        return claim != null && claim != pistonClaim && protects(claim, ClaimFlag.PISTONS);
    }

    // Shared checks

    /** True if {@code player} isn't allowed. Also tells them why. */
    private static boolean denyPlayer(LevelAccessor levelAccessor, BlockPos pos, @Nullable Player player, ClaimFlag flag) {
        if (player == null || !(levelAccessor instanceof Level level) || level.isClientSide()) {
            return false;
        }
        Claim claim = claimAt(level, pos);
        if (claim == null || allows(claim, player, flag)) {
            return false;
        }
        warn(player, claim, flag);
        return true;
    }

    private static boolean denyRule(LevelAccessor levelAccessor, BlockPos pos, ClaimFlag flag) {
        return levelAccessor instanceof Level level && !level.isClientSide() && protects(claimAt(level, pos), flag);
    }

    private static boolean allows(Claim claim, Player player, ClaimFlag flag) {
        if (player instanceof FakePlayer) {
            // Machines (deployers, block breakers) work inside the claim they sit in.
            Claim home = claimAt(player.level(), player.blockPosition());
            return home == claim || claim.isAllowed(flag);
        }
        if (player instanceof ServerPlayer serverPlayer && ClaimManager.isBypassing(serverPlayer)) {
            return true;
        }
        return claim.allows(player.getUUID(), flag);
    }

    private static boolean protects(@Nullable Claim claim, ClaimFlag flag) {
        return claim != null && !claim.isAllowed(flag);
    }

    @Nullable
    private static Claim claimAt(Level level, BlockPos pos) {
        ClaimStore store = store(level);
        return store == null ? null : store.getClaimAt(level.dimension(), pos);
    }

    @Nullable
    private static ClaimStore store(Level level) {
        MinecraftServer server = level.getServer();
        return server == null || level.isClientSide() ? null : ClaimStore.get(server);
    }

    private static void warn(Player player, Claim claim, ClaimFlag flag) {
        if (!(player instanceof ServerPlayer serverPlayer) || player instanceof FakePlayer) {
            return;
        }
        long now = System.currentTimeMillis();
        Long last = LAST_WARNING.get(player.getUUID());
        if (last != null && now - last < WARNING_COOLDOWN_MS) {
            return;
        }
        LAST_WARNING.put(player.getUUID(), now);
        Component message = flag == ClaimFlag.PVP
                ? Component.translatable("message.chunkclaims.denied_pvp", claim.getName())
                : Component.translatable("message.chunkclaims.denied", claim.getOwnerName(), flag.title());
        serverPlayer.displayClientMessage(message.copy().withStyle(ChatFormatting.RED), true);
    }
}
