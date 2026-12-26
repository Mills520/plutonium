package org.mills520.plutonium.client.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.chunk.SectionMesh;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSectionBufferSlice;
import org.mills520.plutonium.client.SliceCache;
import org.mills520.plutonium.client.TerrainMonitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.client.renderer.state.OptionsRenderState;
import org.mills520.plutonium.client.DrawHistory;
import org.mills520.plutonium.client.TerrainUploads;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import net.minecraft.client.renderer.DynamicGpuData;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Final;
import java.util.List;
import java.util.Map;
import com.mojang.blaze3d.systems.RenderSystem;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class DrawGroupMixin {
    @Unique private boolean plutonium$reuse;
    @Unique private static final ChunkSectionLayer[] plutonium$layers = ChunkSectionLayer.values();

    @Shadow @Final private ObjectArrayList<SectionRenderDispatcher.RenderSection> visibleSections;
    @Shadow @Final private OptionsRenderState optionsRenderState;
    @Shadow private SectionRenderDispatcher sectionRenderDispatcher;
    @Unique private DrawHistory plutonium$history;
    @Unique private final TerrainUploads plutonium$uploads = new TerrainUploads();

    @Inject(method = "close", at = @At("HEAD"))
    private void plutonium$dispose(CallbackInfo info) {
        plutonium$uploads.close();
    }

    @WrapOperation(method = "prepareChunkRendersIndirect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeChunkSectionCommands(Ljava/util/List;)[Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private GpuBufferSlice[] plutonium$commands(DynamicGpuData data, List<List<DynamicGpuData.IndexedDraw>> draws,
            Operation<GpuBufferSlice[]> original) {
        if (!plutonium$reuse || draws.isEmpty()) return original.call(data, draws);
        return plutonium$uploads.commands(draws);
    }

    @WrapOperation(method = "prepareChunkRendersIndirect", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/DynamicGpuData;writeChunkSectionsInstanced(Ljava/util/List;)Lcom/mojang/renderpearl/api/buffers/GpuBufferSlice;"))
    private GpuBufferSlice plutonium$instances(DynamicGpuData data, List<DynamicGpuData.ChunkSectionInfo> sections,
            Operation<GpuBufferSlice> original) {
        if (!plutonium$reuse || sections.isEmpty()) return original.call(data, sections);
        return plutonium$uploads.instances(sections);
    }

    @Inject(method = {"close", "clearVisibleSections"}, at = @At("HEAD"))
    private void plutonium$clear(CallbackInfo info) {
        plutonium$history = null;
    }

    @WrapMethod(method = "extractSectionDrawGroups")
    private int plutonium$prepare(boolean flag, List<Object> info, Map<ChunkSectionLayer, List<Object>> draws, Operation<Integer> original) {
        TerrainMonitor monitor = TerrainMonitor.current;
        var device = RenderSystem.tryGetDevice();
        plutonium$reuse = (SliceCache.enabled || monitor != null && monitor.optimize)
                && device != null && "Vulkan".equalsIgnoreCase(device.getDeviceInfo().backendName());
        var dispatcher = sectionRenderDispatcher;
        if (!plutonium$reuse || dispatcher == null || !info.isEmpty()) {
            plutonium$history = null;
            plutonium$reuse = false;
            plutonium$uploads.invalidate();
            return original.call(flag, info, draws);
        }
        if (plutonium$history == null) plutonium$history = new DrawHistory();
        var history = plutonium$history;
        dispatcher.lock();
        try {
            boolean hit = history.matches(dispatcher, visibleSections, flag, optionsRenderState.chunkSectionFadeInTime);
            if (!hit) plutonium$uploads.invalidate();
            if (hit && !SliceCache.verify) return history.reuse(info, draws);
            int result = original.call(flag, info, draws);
            if (hit) history.verify(result, info, draws);
            else history.save(result, info, draws);
            return result;
        } finally {
            dispatcher.unlock();
        }
    }

    @WrapOperation(method = "extractSectionDrawGroups", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;values()[Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;"))
    private ChunkSectionLayer[] plutonium$layerOrder(Operation<ChunkSectionLayer[]> original) {
        return plutonium$reuse ? plutonium$layers : original.call();
    }

    @WrapOperation(method = "extractSectionDrawGroups", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher;getRenderSectionSlice(Lnet/minecraft/client/renderer/chunk/SectionMesh;Lnet/minecraft/client/renderer/chunk/ChunkSectionLayer;)Lnet/minecraft/client/renderer/chunk/SectionRenderDispatcher$RenderSectionBufferSlice;"))
    private RenderSectionBufferSlice plutonium$lookup(SectionRenderDispatcher dispatcher, SectionMesh mesh,
            ChunkSectionLayer layer, Operation<RenderSectionBufferSlice> original, @Local SectionMesh.SectionDraw draw) {
        if (plutonium$reuse) {
            if (draw == null) return null;
            if (mesh instanceof SliceCache.Holder holder) return holder.plutonium$slices(dispatcher).resolve(layer, mesh);
        }
        return original.call(dispatcher, mesh, layer);
    }
}
