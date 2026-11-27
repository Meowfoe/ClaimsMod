package dev.maddie.chunkclaims.client.xaero.mixin;

import dev.maddie.chunkclaims.claim.Claim;
import dev.maddie.chunkclaims.client.ChunkActions;
import dev.maddie.chunkclaims.client.ClientClaimCache;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import xaero.map.element.HoveredMapElementHolder;
import xaero.map.gui.GuiMap;
import xaero.map.gui.IRightClickableElement;
import xaero.map.gui.dropdown.rightclick.RightClickOption;

import java.util.ArrayList;

@Mixin(value = GuiMap.class, remap = false)
public abstract class GuiMapMixin {

    @Unique
    private static final long DOUBLE_CLICK_MS = 350L;

    @Shadow
    private int rightClickX;

    @Shadow
    private int rightClickZ;

    @Shadow
    private ResourceKey<Level> rightClickDim;

    @Shadow
    private int mouseBlockPosX;

    @Shadow
    private int mouseBlockPosZ;

    @Shadow
    private ResourceKey<Level> mouseBlockDim;

    @Shadow
    private HoveredMapElementHolder<?, ?> viewedOnMousePress;

    @Unique
    private long chunkclaims$lastLeftClickMs;

    @Unique
    private long chunkclaims$lastLeftClickChunk = Long.MIN_VALUE;

    @Inject(method = "getRightClickOptions", at = @At("RETURN"))
    private void chunkclaims$addRightClickOptions(CallbackInfoReturnable<ArrayList<RightClickOption>> cir) {
        if (!ChunkActions.canActIn(this.rightClickDim)) {
            return;
        }
        ChunkPos pos = new ChunkPos(this.rightClickX >> 4, this.rightClickZ >> 4);
        ArrayList<RightClickOption> options = cir.getReturnValue();
        IRightClickableElement target = (IRightClickableElement) (Object) this;
        for (ChunkActions.Entry entry : ChunkActions.forChunk(pos, null, ChunkActions::openScreen)) {
            options.add(new RightClickOption(entry.label().getString(), options.size(), target) {
                @Override
                public Component getDisplayName() {
                    return entry.label();
                }

                @Override
                public void onAction(Screen screen) {
                    entry.action().run();
                }
            });
        }
    }

    @Inject(method = "mapClicked", at = @At("HEAD"), cancellable = true)
    private void chunkclaims$onMapClicked(int button, int x, int y, CallbackInfo ci) {
        if (button != 0 || this.viewedOnMousePress != null || !ChunkActions.canActIn(this.mouseBlockDim)) {
            return;
        }
        ChunkPos pos = new ChunkPos(this.mouseBlockPosX >> 4, this.mouseBlockPosZ >> 4);
        long packed = pos.toLong();
        long now = System.currentTimeMillis();
        if (packed == this.chunkclaims$lastLeftClickChunk && (now - this.chunkclaims$lastLeftClickMs) <= DOUBLE_CLICK_MS) {
            Claim claim = ClientClaimCache.at(packed);
            if (claim != null) {
                this.chunkclaims$lastLeftClickChunk = Long.MIN_VALUE;
                this.chunkclaims$lastLeftClickMs = 0L;
                ChunkActions.openScreen(claim);
                ci.cancel();
                return;
            }
        }
        this.chunkclaims$lastLeftClickChunk = packed;
        this.chunkclaims$lastLeftClickMs = now;
    }
}
