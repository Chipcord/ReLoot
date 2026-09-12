package net.chip.reloot.util;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

@Mod.EventBusSubscriber
public class RefillScheduler {

    private static final List<ScheduledRefill> scheduledRefills =
            new ArrayList<>();

    public static void schedule(
            ServerLevel level,
            List<BlockPos> containerPositions,
            ResourceLocation lootTable,
            boolean replace,
            int delaySeconds) {

        ScheduledRefill task = new ScheduledRefill(
                level,
                containerPositions,
                lootTable,
                replace,
                delaySeconds * 20
        );

        task.spawnCountdownEntities();

        scheduledRefills.add(task);
    }

    @SubscribeEvent
    public static void onServerTick(
            TickEvent.ServerTickEvent event) {

        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        Iterator<ScheduledRefill> iterator =
                scheduledRefills.iterator();

        while (iterator.hasNext()) {

            ScheduledRefill task = iterator.next();

            task.ticksRemaining--;

            if (task.ticksRemaining % 20 == 0) {
                task.updateCountdownEntities();
            }

            if (task.ticksRemaining <= 0) {

                for (BlockPos pos : task.containerPositions) {

                    BlockEntity blockEntity =
                            task.level.getBlockEntity(pos);

                    if (blockEntity instanceof ChestBlockEntity chest) {

                        if (task.replace) {
                            chest.clearContent();
                        }

                        chest.setLootTable(
                                task.lootTable,
                                task.level.random.nextLong()
                        );

                        chest.setChanged();

                    } else if (blockEntity instanceof BarrelBlockEntity barrel) {

                        if (task.replace) {
                            barrel.clearContent();
                        }

                        barrel.setLootTable(
                                task.lootTable,
                                task.level.random.nextLong()
                        );

                        barrel.setChanged();
                    }
                }

                task.ticksRemaining =
                        task.initialTicks;

                task.updateCountdownEntities();
            }
        }
    }

    private static class ScheduledRefill {

        final ServerLevel level;

        final List<BlockPos> containerPositions;

        final ResourceLocation lootTable;

        final boolean replace;

        final int initialTicks;

        int ticksRemaining;

        final Map<BlockPos, UUID> countdownEntities =
                new HashMap<>();

        ScheduledRefill(
                ServerLevel level,
                List<BlockPos> containerPositions,
                ResourceLocation lootTable,
                boolean replace,
                int ticksRemaining) {

            this.level = level;

            this.containerPositions =
                    new ArrayList<>(containerPositions);

            this.lootTable = lootTable;

            this.replace = replace;

            this.initialTicks = ticksRemaining;

            this.ticksRemaining = ticksRemaining;
        }

        void spawnCountdownEntities() {

            for (BlockPos pos : containerPositions) {

                ArmorStand stand =
                        new ArmorStand(
                                EntityType.ARMOR_STAND,
                                level
                        );

                stand.setInvisible(true);
                stand.setNoGravity(true);
                stand.setCustomNameVisible(true);

                stand.setCustomName(
                        Component.literal(
                                formatSeconds(
                                        ticksRemaining / 20
                                )
                        )
                );

                stand.setInvulnerable(true);
                stand.setSilent(true);

                stand.setPos(
                        pos.getX() + 0.5,
                        pos.getY() - 1.0,
                        pos.getZ() + 0.5
                );

                level.addFreshEntity(stand);

                countdownEntities.put(
                        pos,
                        stand.getUUID()
                );
            }
        }

        void updateCountdownEntities() {

            int secondsRemaining =
                    ticksRemaining / 20;

            for (Map.Entry<BlockPos, UUID> entry
                    : countdownEntities.entrySet()) {

                UUID uuid = entry.getValue();

                var entity =
                        level.getEntity(uuid);

                if (entity instanceof ArmorStand stand) {

                    stand.setCustomName(
                            Component.literal(
                                    formatSeconds(
                                            secondsRemaining
                                    )
                            )
                    );
                }
            }
        }

        void removeCountdownEntities() {

            for (UUID uuid :
                    countdownEntities.values()) {

                var entity =
                        level.getEntity(uuid);

                if (entity != null) {
                    entity.discard();
                }
            }

            countdownEntities.clear();
        }

        private String formatSeconds(int seconds) {
            return seconds + "s";
        }
    }

    @SubscribeEvent
    public static void onBlockBreak(
            BlockEvent.BreakEvent event) {

        if (!(event.getLevel()
                instanceof ServerLevel level)) {
            return;
        }

        BlockPos pos = event.getPos();

        boolean supportedContainer =
                level.getBlockState(pos).is(Blocks.CHEST)
                        || level.getBlockState(pos).is(Blocks.TRAPPED_CHEST)
                        || level.getBlockState(pos).is(Blocks.BARREL);

        if (!supportedContainer) {
            return;
        }

        for (ScheduledRefill task : scheduledRefills) {

            if (task.level != level) {
                continue;
            }

            if (!task.countdownEntities.containsKey(pos)) {
                continue;
            }

            UUID uuid =
                    task.countdownEntities.get(pos);

            var entity =
                    level.getEntity(uuid);

            if (entity != null) {
                entity.discard();
            }

            task.countdownEntities.remove(pos);
            task.containerPositions.remove(pos);
        }
    }

    @SubscribeEvent
    public static void onServerStopping(
            ServerStoppingEvent event) {

        clearAllScheduledRefills();
    }

    @SubscribeEvent
    public static void onLevelUnload(
            LevelEvent.Unload event) {

        if (!event.getLevel().isClientSide()) {
            clearAllScheduledRefills();
        }
    }

    public static void clearAllScheduledRefills() {

        for (ScheduledRefill task :
                scheduledRefills) {

            task.removeCountdownEntities();
        }

        scheduledRefills.clear();
    }
}