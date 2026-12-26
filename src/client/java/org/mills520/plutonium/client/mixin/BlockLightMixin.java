package org.mills520.plutonium.client.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.BlockLightEngine;
import net.minecraft.world.level.lighting.BlockLightSectionStorage;
import net.minecraft.world.level.lighting.LightEngine;
import org.mills520.plutonium.client.LightBatch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BlockLightEngine.class)
@SuppressWarnings({"rawtypes", "unchecked"})
abstract class BlockLightMixin extends LightEngine implements LightBatch.Engine {
    @Unique private LightBatch plutonium$active;
    @Unique private final BlockPos.MutableBlockPos plutonium$cursor = new BlockPos.MutableBlockPos();
    @Shadow protected abstract int getEmission(long pos, BlockState state);

    protected BlockLightMixin(LightChunkGetter source, BlockLightSectionStorage storage) {
        super(source, storage);
    }

    public void plutonium$activate(LightBatch batch) {
        plutonium$active = batch;
    }

    @Inject(method = "propagateIncrease", at = @At("HEAD"), cancellable = true)
    private void plutonium$spread(long pos, long entry, int level, CallbackInfo callback) {
        LightBatch batch = plutonium$active;
        if (batch == null) return;
        callback.cancel();
        LightBatch.Storage data = (LightBatch.Storage) storage;
        BlockState source = QueueEntry.isFromEmptyShape(entry) ? Blocks.AIR.defaultBlockState() : null;
        for (Direction direction : PROPAGATION_DIRECTIONS) {
            if (!QueueEntry.shouldPropagateInDirection(entry, direction)) continue;
            long next = BlockPos.offset(pos, direction);
            int previous = batch.level(data, next);
            if (previous < 0 || previous >= level - 1) continue;
            BlockState target = getState(plutonium$cursor.set(next));
            int result = level - getOpacity(target);
            if (result <= previous) continue;
            if (source == null) source = getState(plutonium$cursor.set(pos));
            if (shapeOccludes(source, target, direction)) continue;
            batch.write(data, next, result);
            if (result > 1) enqueueIncrease(next, QueueEntry.increaseSkipOneDirection(result, isEmptyShape(target), direction.getOpposite()));
        }
    }

    @Inject(method = "propagateDecrease", at = @At("HEAD"), cancellable = true)
    private void plutonium$fade(long pos, long entry, CallbackInfo callback) {
        LightBatch batch = plutonium$active;
        if (batch == null) return;
        callback.cancel();
        LightBatch.Storage data = (LightBatch.Storage) storage;
        int level = QueueEntry.getFromLevel(entry);
        for (Direction direction : PROPAGATION_DIRECTIONS) {
            if (!QueueEntry.shouldPropagateInDirection(entry, direction)) continue;
            long next = BlockPos.offset(pos, direction);
            int previous = batch.level(data, next);
            if (previous <= 0) continue;
            Direction back = direction.getOpposite();
            if (previous >= level) {
                enqueueIncrease(next, QueueEntry.increaseOnlyOneDirection(previous, false, back));
                continue;
            }
            BlockState target = getState(plutonium$cursor.set(next));
            int emission = getEmission(next, target);
            batch.write(data, next, 0);
            if (emission < previous) enqueueDecrease(next, QueueEntry.decreaseSkipOneDirection(previous, back));
            if (emission > 0) enqueueIncrease(next, QueueEntry.increaseLightFromEmission(emission, isEmptyShape(target)));
        }
    }
}
