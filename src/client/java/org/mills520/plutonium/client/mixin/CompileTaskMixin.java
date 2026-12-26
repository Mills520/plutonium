package org.mills520.plutonium.client.mixin;

import net.minecraft.client.renderer.chunk.SectionRenderDispatcher.RenderSection.SectionTask.SectionTaskResult;
import org.mills520.plutonium.client.TerrainMonitor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.lang.management.ManagementFactory;
import java.lang.management.ThreadMXBean;

@Mixin(targets = "net.minecraft.client.renderer.chunk.SectionRenderDispatcher$RenderSection$CompileTask")
abstract class CompileTaskMixin {
    @Unique private static final ThreadMXBean plutonium$threads = ManagementFactory.getThreadMXBean();
    @Unique private long plutonium$start;
    @Unique private TerrainMonitor plutonium$session;

    @Inject(method = "doTask", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/chunk/SectionCompiler;compile(Lnet/minecraft/core/SectionPos;Lnet/minecraft/client/renderer/chunk/RenderSectionRegion;Lcom/mojang/blaze3d/vertex/VertexSorting;Lnet/minecraft/client/renderer/SectionBufferBuilderPack;)Lnet/minecraft/client/renderer/chunk/SectionCompiler$Results;"))
    private void plutonium$started(CallbackInfoReturnable<SectionTaskResult> info) {
        plutonium$session = TerrainMonitor.current;
        if (plutonium$session != null) {
            plutonium$session.builds.increment();
            plutonium$start = plutonium$threads.isCurrentThreadCpuTimeSupported() ?
                    plutonium$threads.getCurrentThreadCpuTime() : -1;
        }
    }

    @Inject(method = "doTask", at = @At("RETURN"))
    private void plutonium$finished(CallbackInfoReturnable<SectionTaskResult> info) {
        TerrainMonitor session = plutonium$session;
        plutonium$session = null;
        if (session == null) {
            return;
        }
        long cpu = plutonium$start < 0 ? 0 : Math.max(0, plutonium$threads.getCurrentThreadCpuTime() - plutonium$start);
        session.compileCpu.add(cpu);
        if (info.getReturnValue() == SectionTaskResult.CANCELLED) {
            session.cancelled.increment();
            session.cancelledCpu.add(cpu);
        }
    }
}
