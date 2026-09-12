package net.chip.reloot.commands;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.ResourceLocationArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

import java.util.ArrayList;
import java.util.List;

public class ReLootCommand {

    public enum ContainerType {
        CHEST,
        TRAPPED_CHEST,
        BARREL,
        ALL
    }

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("reloot")
                        .requires(source -> source.hasPermission(2))

                        .then(Commands.literal("chest")
                                .then(createGenerateNewLootCommand(ContainerType.CHEST))
                                .then(createRegenerateAllLootCommand(ContainerType.CHEST))
                        )

                        .then(Commands.literal("trapped_chest")
                                .then(createGenerateNewLootCommand(ContainerType.TRAPPED_CHEST))
                                .then(createRegenerateAllLootCommand(ContainerType.TRAPPED_CHEST))
                        )

                        .then(Commands.literal("barrel")
                                .then(createGenerateNewLootCommand(ContainerType.BARREL))
                                .then(createRegenerateAllLootCommand(ContainerType.BARREL))
                        )

                        .then(Commands.literal("all")
                                .then(createGenerateNewLootCommand(ContainerType.ALL))
                                .then(createRegenerateAllLootCommand(ContainerType.ALL))
                        )
        );
    }

    /*
     * /reloot <type> generateNewLoot <loottable>
     * /reloot <type> generateNewLoot <loottable> <radius>
     * /reloot <type> generateNewLoot <loottable> <radius> <mode>
     * /reloot <type> generateNewLoot <loottable> <radius> <mode> refill <time>
     */
    private static ArgumentBuilder<CommandSourceStack, ?> createGenerateNewLootCommand(
            ContainerType containerType) {

        return Commands.literal("generateNewLoot")
                .then(Commands.argument("loottable", ResourceLocationArgument.id())

                        // No radius: default to 50
                        .executes(ctx -> convert(
                                ctx.getSource(),
                                containerType,
                                ResourceLocationArgument.getId(ctx, "loottable"),
                                50,
                                false,
                                -1
                        ))

                        .then(Commands.argument(
                                                "radius",
                                                IntegerArgumentType.integer(1)
                                        )

                                        // Radius supplied, default mode = keep
                                        .executes(ctx -> convert(
                                                ctx.getSource(),
                                                containerType,
                                                ResourceLocationArgument.getId(ctx, "loottable"),
                                                IntegerArgumentType.getInteger(ctx, "radius"),
                                                false,
                                                -1
                                        ))

                                        .then(Commands.argument(
                                                                "mode",
                                                                StringArgumentType.word()
                                                        )

                                                        // Mode supplied, no refill
                                                        .executes(ctx -> convert(
                                                                ctx.getSource(),
                                                                containerType,
                                                                ResourceLocationArgument.getId(ctx, "loottable"),
                                                                IntegerArgumentType.getInteger(ctx, "radius"),
                                                                StringArgumentType.getString(ctx, "mode")
                                                                        .equalsIgnoreCase("replace"),
                                                                -1
                                                        ))

                                                        // /... <mode> refill <time>
                                                        .then(Commands.literal("refill")
                                                                .then(Commands.argument(
                                                                                        "time",
                                                                                        IntegerArgumentType.integer(1)
                                                                                )
                                                                                .executes(ctx -> convert(
                                                                                        ctx.getSource(),
                                                                                        containerType,
                                                                                        ResourceLocationArgument.getId(
                                                                                                ctx,
                                                                                                "loottable"
                                                                                        ),
                                                                                        IntegerArgumentType.getInteger(
                                                                                                ctx,
                                                                                                "radius"
                                                                                        ),
                                                                                        StringArgumentType.getString(
                                                                                                ctx,
                                                                                                "mode"
                                                                                        ).equalsIgnoreCase("replace"),
                                                                                        IntegerArgumentType.getInteger(
                                                                                                ctx,
                                                                                                "time"
                                                                                        )
                                                                                ))
                                                                )
                                                        )
                                        )
                        )
                );
    }

    /*
     * /reloot <type> regenerateAllLoot <loottable>
     * /reloot <type> regenerateAllLoot <loottable> <mode>
     * /reloot <type> regenerateAllLoot <loottable> <mode> refill <time>
     */
    private static ArgumentBuilder<CommandSourceStack, ?> createRegenerateAllLootCommand(
            ContainerType containerType) {

        return Commands.literal("regenerateAllLoot")
                .then(Commands.argument(
                                        "loottable",
                                        ResourceLocationArgument.id()
                                )

                                // Default mode = keep
                                .executes(ctx -> convertAllLoadedChunks(
                                        ctx.getSource(),
                                        containerType,
                                        ResourceLocationArgument.getId(ctx, "loottable"),
                                        false,
                                        -1
                                ))

                                .then(Commands.argument(
                                                        "mode",
                                                        StringArgumentType.word()
                                                )

                                                // Mode supplied, no refill
                                                .executes(ctx -> convertAllLoadedChunks(
                                                        ctx.getSource(),
                                                        containerType,
                                                        ResourceLocationArgument.getId(ctx, "loottable"),
                                                        StringArgumentType.getString(ctx, "mode")
                                                                .equalsIgnoreCase("replace"),
                                                        -1
                                                ))

                                                // /... <mode> refill <time>
                                                .then(Commands.literal("refill")
                                                        .then(Commands.argument(
                                                                                "time",
                                                                                IntegerArgumentType.integer(1)
                                                                        )
                                                                        .executes(ctx -> convertAllLoadedChunks(
                                                                                ctx.getSource(),
                                                                                containerType,
                                                                                ResourceLocationArgument.getId(
                                                                                        ctx,
                                                                                        "loottable"
                                                                                ),
                                                                                StringArgumentType.getString(
                                                                                        ctx,
                                                                                        "mode"
                                                                                ).equalsIgnoreCase("replace"),
                                                                                IntegerArgumentType.getInteger(
                                                                                        ctx,
                                                                                        "time"
                                                                                )
                                                                        ))
                                                        )
                                                )
                                )
                );
    }

    private static int convert(
            CommandSourceStack source,
            ContainerType containerType,
            ResourceLocation lootTable,
            int radius,
            boolean replace,
            int refillDelaySeconds) {

        ServerLevel level = source.getLevel();
        BlockPos center = BlockPos.containing(source.getPosition());

        List<BlockPos> containerPositions = new ArrayList<>();

        int converted = 0;

        for (BlockPos pos : BlockPos.betweenClosed(
                center.offset(-radius, -radius, -radius),
                center.offset(radius, radius, radius))) {

            BlockEntity blockEntity = level.getBlockEntity(pos);

            if (!isMatchingContainer(blockEntity, containerType)) {
                continue;
            }

            if (blockEntity instanceof ChestBlockEntity chest) {

                if (replace) {
                    chest.clearContent();
                }

                chest.setLootTable(
                        lootTable,
                        level.random.nextLong()
                );

                chest.setChanged();

                converted++;
                containerPositions.add(pos.immutable());

            } else if (blockEntity instanceof BarrelBlockEntity barrel) {

                if (replace) {
                    barrel.clearContent();
                }

                barrel.setLootTable(
                        lootTable,
                        level.random.nextLong()
                );

                barrel.setChanged();

                converted++;
                containerPositions.add(pos.immutable());
            }
        }

        if (refillDelaySeconds > 0 && !containerPositions.isEmpty()) {
            scheduleRefill(
                    level,
                    containerPositions,
                    lootTable,
                    replace,
                    refillDelaySeconds
            );
        }

        String mode = replace ? "replace" : "keep";
        String containerName = getContainerDisplayName(containerType);

        String message = "Converted "
                + converted
                + " "
                + containerName
                + " within radius "
                + radius
                + " using loot table "
                + lootTable
                + " ("
                + mode
                + ")";

        source.sendSuccess(
                () -> Component.literal(message),
                true
        );

        return Command.SINGLE_SUCCESS;
    }

    private static int convertAllLoadedChunks(
            CommandSourceStack source,
            ContainerType containerType,
            ResourceLocation lootTable,
            boolean replace,
            int refillDelaySeconds) {

        ServerLevel level = source.getLevel();

        List<BlockPos> containerPositions = new ArrayList<>();

        int converted = 0;

        BlockPos center = BlockPos.containing(source.getPosition());

        int chunkRadius = 64;

        int centerChunkX = center.getX() >> 4;
        int centerChunkZ = center.getZ() >> 4;

        for (int dx = -chunkRadius; dx <= chunkRadius; dx++) {
            for (int dz = -chunkRadius; dz <= chunkRadius; dz++) {

                int chunkX = centerChunkX + dx;
                int chunkZ = centerChunkZ + dz;

                if (!level.hasChunk(chunkX, chunkZ)) {
                    continue;
                }

                LevelChunk chunk = level.getChunk(chunkX, chunkZ);

                if (chunk == null) {
                    continue;
                }

                for (BlockEntity blockEntity : chunk.getBlockEntities().values()) {

                    if (!isMatchingContainer(blockEntity, containerType)) {
                        continue;
                    }

                    if (blockEntity instanceof ChestBlockEntity chest) {

                        if (replace) {
                            chest.clearContent();
                        }

                        chest.setLootTable(
                                lootTable,
                                level.random.nextLong()
                        );

                        chest.setChanged();

                        converted++;

                        containerPositions.add(
                                chest.getBlockPos().immutable()
                        );

                    } else if (blockEntity instanceof BarrelBlockEntity barrel) {

                        if (replace) {
                            barrel.clearContent();
                        }

                        barrel.setLootTable(
                                lootTable,
                                level.random.nextLong()
                        );

                        barrel.setChanged();

                        converted++;

                        containerPositions.add(
                                barrel.getBlockPos().immutable()
                        );
                    }
                }
            }
        }

        if (refillDelaySeconds > 0 && !containerPositions.isEmpty()) {
            scheduleRefill(
                    level,
                    containerPositions,
                    lootTable,
                    replace,
                    refillDelaySeconds
            );
        }

        String mode = replace ? "replace" : "keep";
        String containerName = getContainerDisplayName(containerType);

        String message = "Converted "
                + converted
                + " "
                + containerName
                + " in loaded chunks using loot table "
                + lootTable
                + " ("
                + mode
                + ")";

        source.sendSuccess(
                () -> Component.literal(message),
                true
        );

        return Command.SINGLE_SUCCESS;
    }

    private static boolean isMatchingContainer(
            BlockEntity blockEntity,
            ContainerType containerType) {

        if (blockEntity == null) {
            return false;
        }

        return switch (containerType) {

            case CHEST ->
                    blockEntity instanceof ChestBlockEntity
                            && blockEntity.getBlockState().is(Blocks.CHEST);

            case TRAPPED_CHEST ->
                    blockEntity instanceof ChestBlockEntity
                            && blockEntity.getBlockState().is(Blocks.TRAPPED_CHEST);

            case BARREL ->
                    blockEntity instanceof BarrelBlockEntity;

            case ALL ->
                    (blockEntity instanceof ChestBlockEntity)
                            || (blockEntity instanceof BarrelBlockEntity);
        };
    }

    private static String getContainerDisplayName(
            ContainerType containerType) {

        return switch (containerType) {

            case CHEST -> "chests";

            case TRAPPED_CHEST -> "trapped chests";

            case BARREL -> "barrels";

            case ALL -> "containers";
        };
    }

    private static void scheduleRefill(
            ServerLevel level,
            List<BlockPos> containerPositions,
            ResourceLocation lootTable,
            boolean replace,
            int delaySeconds) {

        net.chip.reloot.util.RefillScheduler.schedule(
                level,
                containerPositions,
                lootTable,
                replace,
                delaySeconds
        );
    }
}
