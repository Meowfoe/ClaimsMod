package dev.maddie.chunkclaims.client.xaero;

import net.neoforged.fml.loading.FMLLoader;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.List;
import java.util.Set;

/**
 * Only enables each Xaero mixin when the matching optional Xaero mod is actually present on the client.
 */
public final class XaeroMixinPlugin implements IMixinConfigPlugin {

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!FMLLoader.getDist().isClient()) {
            return false;
        }
        LoadingModList mods = LoadingModList.get();
        if (mods == null) {
            return false;
        }
        if (mixinClassName.endsWith("WorldMapHighlighterRegistryMixin") || mixinClassName.endsWith("GuiMapMixin")) {
            return mods.getModFileById("xaeroworldmap") != null;
        }
        if (mixinClassName.endsWith("MinimapHighlighterRegistryMixin")) {
            return mods.getModFileById("xaerominimap") != null || mods.getModFileById("xaerobetterpvp") != null;
        }
        return false;
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }
}
