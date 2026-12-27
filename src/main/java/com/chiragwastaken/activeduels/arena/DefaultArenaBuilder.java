package com.chiragwastaken.activeduels.arena;

import com.chiragwastaken.activeduels.util.Compat;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

/**
 * Builds the bundled round arena procedurally. No external schematic dependency is needed,
 * and every block is resolved through {@link Compat} so the design adapts to old and new servers.
 *
 * <p>Layout (centre = floor block at centerX/floorY/centerZ):</p>
 * <ul>
 *   <li>Fighting floor: radius 15 blocks (about 30 blocks across) of dirt, coarse dirt, stone,
 *       andesite, granite, cobblestone, mossy cobblestone, podzol and gravel, with stone medallion rings.</li>
 *   <li>Obsidian border: one block thick around the fighting floor (radius 15 to 16).</li>
 *   <li>Red stained glass barrier: radius 16 to 17, from the gallery floor to the top of the wall.</li>
 *   <li>Spectator gallery: ring radius 17 to 19.9, raised two blocks, built from stone bricks,
 *       cracked/mossy/chiseled stone bricks, polished andesite, stone and bricks.</li>
 *   <li>Outer wall: radius 19.9 to 21, extending from floor level up to wall-height with
 *       stone brick/deepslate masonry and embedded sea lanterns every 30 degrees.</li>
 *   <li>Underlay: under every column of the arena there are up to 10 layers of mixed dirt, cobblestone,
 *       stone, granite, andesite, diorite, tuff and deepslate, resting on a solid bedrock layer.
 *       Fighters may dig through the floor and the 10 layers, but never the bedrock or the arena rim.</li>
 * </ul>
 */
public final class DefaultArenaBuilder {
    public static final double FIGHT_RADIUS = 15.0D;
    public static final double RIM_RADIUS = 16.0D;
    public static final double GLASS_RADIUS = 17.0D;
    public static final double WALK_RADIUS = 19.9D;
    public static final double OUTER_RADIUS = 21.0D;
    /** Number of diggable layers directly below the top floor. */
    public static final int SUPPORT_DEPTH = 10;
    /** Number of unbreakable bedrock layers below the diggable support layers. */
    public static final int BEDROCK_DEPTH = 1;
    /** Total depth of the underlay below the top floor: 10 diggable layers + 1 bedrock layer. */
    public static final int UNDERLAY_DEPTH = SUPPORT_DEPTH + BEDROCK_DEPTH;
    public static final int TEMPLATE_SIZE = 43; // -21 .. +21
    public static final int WALL_MIN = 12;
    public static final int WALL_MAX = 160;

    private static final int[] FLOOR_WEIGHTS = {28, 22, 18, 10, 6, 4, 5, 4, 3};
    private static final int[] WALK_WEIGHTS = {28, 16, 12, 14, 14, 6, 6, 4};
    private static final int[] WALL_WEIGHTS = {24, 18, 13, 10, 9, 7, 8, 6, 5};

    private DefaultArenaBuilder() {
    }

    public static final class Result {
        public final int wallHeight;
        public final int floorY;
        public final int bedrockY;
        public final int blocksPlaced;

        Result(int wallHeight, int floorY, int bedrockY, int blocksPlaced) {
            this.wallHeight = wallHeight;
            this.floorY = floorY;
            this.bedrockY = bedrockY;
            this.blocksPlaced = blocksPlaced;
        }
    }

    /** Lowest Y of the arena underlay for a floor at floorY: 10 layers below the floor, then bedrock. */
    public static int bedrockY(World world, int floorY) {
        int worldMinY = Compat.worldMinY(world);
        return Math.max(worldMinY, floorY - UNDERLAY_DEPTH);
    }

    /** Builds the arena. The caller must ensure floorY .. floorY+wallHeight-1 fits inside the world. */
    public static Result build(World world, int centerX, int floorY, int centerZ, int requestedWallHeight) {
        int wallHeight = Math.max(WALL_MIN, Math.min(WALL_MAX, requestedWallHeight));
        int worldMaxY = world.getMaxHeight() - 1;
        if (floorY + wallHeight - 1 > worldMaxY) {
            wallHeight = worldMaxY - floorY + 1;
        }
        if (wallHeight < WALL_MIN) {
            throw new IllegalArgumentException("Not enough vertical room at Y=" + floorY + " for a " + WALL_MIN + "-block wall");
        }
        int wallTop = floorY + wallHeight - 1;
        int worldMinY = Compat.worldMinY(world);
        int bedrockY = bedrockY(world, floorY);
        int placed = 0;

        Material air = Compat.material("air");
        Material obsidian = Compat.material("obsidian", "obsidian", "stone");
        Material glass = Compat.material("red_stained_glass", "stained_glass", "glass");
        Material light = Compat.material("sea_lantern", "glowstone", "torch");
        Material deepslateBrick = Compat.material("deepslate_bricks", "stone_bricks", "stone");
        Material deepslateTile = Compat.material("deepslate_tiles", "stone_bricks", "stone");

        Material[] floorPalette = floorPalette();
        Material[] walkPalette = walkPalette();
        Material[] wallPalette = wallPalette(deepslateBrick, deepslateTile);

        for (int dx = -21; dx <= 21; dx++) {
            for (int dz = -21; dz <= 21; dz++) {
                double dist = Math.sqrt((double) dx * dx + (double) dz * dz);
                if (dist > OUTER_RADIUS + 0.0001D) {
                    continue;
                }
                int x = centerX + dx;
                int z = centerZ + dz;
                int hash = hash(dx, dz, 0);

                // Shared underlay: diggable mixed layers down to the bedrock layer.
                placed += placeUnderlayColumn(world, x, floorY, z, bedrockY, worldMinY, dx, dz, deepslateBrick, deepslateTile);

                if (dist <= FIGHT_RADIUS + 0.0001D) {
                    // Fighting floor: dirt/coarse dirt/stone composition with stone medallion rings.
                    placed += set(world, x, floorY, z, fightFloorMaterial(dx, dz, dist, hash, floorPalette), worldMinY);
                    for (int y = floorY + 1; y <= wallTop; y++) {
                        placed += set(world, x, y, z, air, worldMinY);
                    }
                } else if (dist <= RIM_RADIUS + 0.0001D) {
                    // Obsidian border.
                    placed += set(world, x, floorY, z, obsidian, worldMinY);
                    for (int y = floorY + 1; y <= wallTop; y++) {
                        placed += set(world, x, y, z, air, worldMinY);
                    }
                } else if (dist <= GLASS_RADIUS + 0.0001D) {
                    // Red stained glass barrier with a stone plinth.
                    placed += set(world, x, floorY, z, brickLike(hash, deepslateBrick), worldMinY);
                    placed += set(world, x, floorY + 1, z, brickLike(hash, deepslateBrick), worldMinY);
                    placed += set(world, x, floorY + 2, z, brickLike(hash, deepslateBrick), worldMinY);
                    for (int y = floorY + 3; y <= wallTop; y++) {
                        placed += set(world, x, y, z, glass, worldMinY);
                    }
                } else if (dist <= WALK_RADIUS + 0.0001D) {
                    // Raised spectator gallery (top at floorY + 2, so players stand at floorY + 3).
                    placed += set(world, x, floorY, z, brickLike(hash, deepslateBrick), worldMinY);
                    placed += set(world, x, floorY + 1, z, brickLike(hash, hash(dx, dz, 1) % 3 == 0 ? deepslateTile : deepslateBrick), worldMinY);
                    placed += set(world, x, floorY + 2, z, pick(walkPalette, WALK_WEIGHTS, hash(dx, dz, 2)), worldMinY);
                    for (int y = floorY + 3; y <= wallTop; y++) {
                        placed += set(world, x, y, z, air, worldMinY);
                    }
                } else {
                    // Outer wall from floor to wall top, with embedded lights and a finished rim.
                    for (int y = floorY; y <= wallTop; y++) {
                        Material material = wallMaterial(dx, dz, y, dist, floorY, wallTop, wallPalette, light);
                        placed += set(world, x, y, z, material, worldMinY);
                    }
                }
            }
        }
        return new Result(wallHeight, floorY, bedrockY, placed);
    }

    /**
     * Rebuilds only the underlay (the 10 mixed layers and the bedrock layer) below an existing floor.
     * Used to upgrade arenas generated by older versions without touching the floor or anything above it.
     *
     * @return the Y of the bedrock layer that was placed
     */
    public static int buildUnderlay(World world, int centerX, int floorY, int centerZ) {
        int worldMinY = Compat.worldMinY(world);
        int bedrockY = bedrockY(world, floorY);
        Material deepslateBrick = Compat.material("deepslate_bricks", "stone_bricks", "stone");
        Material deepslateTile = Compat.material("deepslate_tiles", "stone_bricks", "stone");
        for (int dx = -21; dx <= 21; dx++) {
            for (int dz = -21; dz <= 21; dz++) {
                double dist = Math.sqrt((double) dx * dx + (double) dz * dz);
                if (dist > OUTER_RADIUS + 0.0001D) {
                    continue;
                }
                placeUnderlayColumn(world, centerX + dx, floorY, centerZ + dz, bedrockY, worldMinY, dx, dz, deepslateBrick, deepslateTile);
            }
        }
        return bedrockY;
    }

    /** Places the underlay layers for one column. The column at bedrockY is always solid bedrock. */
    private static int placeUnderlayColumn(World world, int x, int floorY, int z, int bedrockY, int worldMinY,
                                           int dx, int dz, Material deepslateBrick, Material deepslateTile) {
        int placed = 0;
        Material bedrock = Compat.material("bedrock", "obsidian", "stone");
        for (int y = floorY - 1; y >= bedrockY; y--) {
            int depth = floorY - y;
            Material material = y == bedrockY
                    ? bedrock
                    : supportMaterial(depth, hash(dx, dz, y), deepslateBrick, deepslateTile);
            placed += set(world, x, y, z, material, worldMinY);
        }
        return placed;
    }

    private static Material fightFloorMaterial(int dx, int dz, double dist, int hash, Material[] palette) {
        // Centre medallion.
        if (dist <= 1.5D) {
            return Compat.material("chiseled_stone_bricks", "stone_bricks", "stone");
        }
        if (dist <= 2.8D) {
            return Compat.material("polished_andesite", "stone", "stone");
        }
        // Two decorative stone rings break up the earthy floor without hiding it.
        if (dist > 7.3D && dist <= 8.3D) {
            return (hash & 3) == 0 ? Compat.material("chiseled_stone_bricks", "stone_bricks", "stone")
                    : Compat.material("stone_bricks", "stone", "stone");
        }
        if (dist > 13.0D && dist <= 13.8D) {
            return Compat.material("cobblestone", "stone", "stone");
        }
        return pick(palette, FLOOR_WEIGHTS, hash);
    }

    private static Material wallMaterial(int dx, int dz, int y, double dist, int floorY, int wallTop,
                                         Material[] palette, Material light) {
        // 12 evenly spaced vertical light strips (every 30 degrees).
        double angle = Math.atan2(dz, dx);
        double segment = Math.PI / 6.0D;
        double steps = angle / segment;
        double distanceToRay = Math.abs(steps - Math.round(steps)) * segment * Math.max(1.0D, dist);
        boolean onRay = distanceToRay < 0.40D && dist > 20.15D;
        if (onRay && (y == floorY + 6 || y == wallTop - 7)) {
            return light;
        }
        if (y >= wallTop - 1) {
            // Finished rim of polished stone, stone bricks and chiseled blocks.
            return pick(new Material[]{
                    Compat.material("polished_andesite", "stone", "stone"),
                    Compat.material("stone_bricks", "stone_bricks", "stone"),
                    Compat.material("chiseled_stone_bricks", "stone_bricks", "stone")
            }, new int[]{5, 4, 2}, hash(dx, dz, y));
        }
        return pick(palette, WALL_WEIGHTS, hash(dx, dz, y / 2));
    }

    /** Mixed ground materials for the diggable layers below the floor (depth 1 = directly below the floor). */
    private static Material supportMaterial(int depth, int hash, Material deepslateBrick, Material deepslateTile) {
        if (depth <= 1) {
            // Topsoil layer: dirt, coarse dirt, cobblestone and a little stone.
            return pick(new Material[]{
                    Compat.material("dirt", "dirt", "stone"),
                    Compat.material("coarse_dirt", "dirt", "stone"),
                    Compat.material("cobblestone", "stone"),
                    Compat.material("stone", "stone"),
                    Compat.material("andesite", "stone"),
                    Compat.material("granite", "stone"),
                    Compat.material("tuff", "stone"),
                    Compat.material("deepslate", "stone")
            }, new int[]{16, 12, 18, 22, 10, 6, 4, 6}, hash);
        }
        if (depth <= 4) {
            return pick(new Material[]{
                    Compat.material("stone", "stone"),
                    Compat.material("cobblestone", "stone"),
                    Compat.material("andesite", "stone"),
                    Compat.material("granite", "stone"),
                    Compat.material("diorite", "stone"),
                    Compat.material("tuff", "stone"),
                    Compat.material("deepslate", "stone"),
                    deepslateBrick
            }, new int[]{22, 18, 12, 8, 8, 8, 12, 4}, hash >>> 2);
        }
        if (depth <= 8) {
            return pick(new Material[]{
                    Compat.material("stone", "stone"),
                    Compat.material("cobblestone", "stone"),
                    Compat.material("andesite", "stone"),
                    Compat.material("diorite", "stone"),
                    Compat.material("granite", "stone"),
                    Compat.material("deepslate", "stone"),
                    deepslateBrick,
                    deepslateTile
            }, new int[]{20, 14, 12, 8, 6, 20, 10, 6}, hash >>> 4);
        }
        // Deepest layers just above the bedrock: dense stone mix.
        return pick(new Material[]{
                Compat.material("cobblestone", "stone"),
                Compat.material("stone", "stone"),
                Compat.material("deepslate", "stone"),
                Compat.material("andesite", "stone"),
                deepslateTile,
                deepslateBrick
        }, new int[]{22, 20, 24, 12, 12, 10}, hash >>> 6);
    }

    private static Material brickLike(int hash, Material deepslateBrick) {
        switch (hash & 3) {
            case 0:
                return Compat.material("stone_bricks", "stone_bricks", "stone");
            case 1:
                return Compat.material("cracked_stone_bricks", "stone_bricks", "stone");
            case 2:
                return Compat.material("mossy_stone_bricks", "stone_bricks", "stone");
            default:
                return deepslateBrick;
        }
    }

    private static Material[] floorPalette() {
        return new Material[]{
                Compat.material("dirt", "dirt", "stone"),
                Compat.material("coarse_dirt", "dirt", "stone"),
                Compat.material("stone", "stone"),
                Compat.material("andesite", "stone"),
                Compat.material("cobblestone", "stone"),
                Compat.material("mossy_cobblestone", "cobblestone", "stone"),
                Compat.material("granite", "stone"),
                Compat.material("podzol", "dirt", "stone"),
                Compat.material("gravel", "dirt", "stone")
        };
    }

    private static Material[] walkPalette() {
        return new Material[]{
                Compat.material("stone_bricks", "stone_bricks", "stone"),
                Compat.material("cracked_stone_bricks", "stone_bricks", "stone"),
                Compat.material("mossy_stone_bricks", "stone_bricks", "stone"),
                Compat.material("polished_andesite", "stone"),
                Compat.material("stone", "stone"),
                Compat.material("chiseled_stone_bricks", "stone_bricks", "stone"),
                Compat.material("bricks", "stone_bricks", "stone"),
                Compat.material("andesite", "stone")
        };
    }

    private static Material[] wallPalette(Material deepslateBrick, Material deepslateTile) {
        return new Material[]{
                Compat.material("stone_bricks", "stone_bricks", "stone"),
                deepslateBrick,
                Compat.material("cracked_stone_bricks", "stone_bricks", "stone"),
                Compat.material("mossy_stone_bricks", "stone_bricks", "stone"),
                Compat.material("polished_andesite", "stone"),
                Compat.material("chiseled_stone_bricks", "stone_bricks", "stone"),
                Compat.material("cobblestone", "stone"),
                deepslateTile,
                Compat.material("bricks", "stone_bricks", "stone")
        };
    }

    private static Material pick(Material[] palette, int[] weights, int hash) {
        int total = 0;
        for (int weight : weights) {
            total += weight;
        }
        int target = (hash & 0x7fffffff) % Math.max(1, total);
        int running = 0;
        for (int i = 0; i < palette.length && i < weights.length; i++) {
            running += weights[i];
            if (target < running) {
                return palette[i];
            }
        }
        return palette[0];
    }

    private static int hash(int dx, int dz, int y) {
        int h = dx * 73856093 ^ dz * 19349663 ^ y * 83492791;
        h ^= (h >>> 13);
        h *= 0x5bd1e995;
        h ^= (h >>> 15);
        return h & 0x7fffffff;
    }

    private static int set(World world, int x, int y, int z, Material material, int worldMinY) {
        if (material == null || y < worldMinY || y >= world.getMaxHeight()) {
            return 0;
        }
        Block block = world.getBlockAt(x, y, z);
        BlockData data = material.createBlockData();
        if (block.getBlockData().equals(data)) {
            return 0;
        }
        block.setBlockData(data, false);
        return 1;
    }

    /**
     * Suggested floor Y for auto-generated arenas: the local surface, raised if needed so the
     * full 10-layer underlay plus bedrock layer fits above the world's minimum height.
     */
    public static int suggestFloorY(World world, int centerX, int centerZ, int wallHeight) {
        int surface = world.getHighestBlockYAt(centerX, centerZ);
        int worldMinY = Compat.worldMinY(world);
        int minFloor = worldMinY + UNDERLAY_DEPTH;
        int maxFloor = world.getMaxHeight() - wallHeight - 2;
        if (surface < minFloor) {
            surface = minFloor;
        }
        if (surface > maxFloor) {
            surface = maxFloor;
        }
        return Math.max(worldMinY + 1, surface);
    }
}
