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
 * </ul>
 */
public final class DefaultArenaBuilder {
    public static final double FIGHT_RADIUS = 15.0D;
    public static final double RIM_RADIUS = 16.0D;
    public static final double GLASS_RADIUS = 17.0D;
    public static final double WALK_RADIUS = 19.9D;
    public static final double OUTER_RADIUS = 21.0D;
    public static final int SUPPORT_DEPTH = 4;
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
        public final int blocksPlaced;

        Result(int wallHeight, int floorY, int blocksPlaced) {
            this.wallHeight = wallHeight;
            this.floorY = floorY;
            this.blocksPlaced = blocksPlaced;
        }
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

                if (dist <= FIGHT_RADIUS + 0.0001D) {
                    // Fighting floor: dirt/coarse dirt/stone composition with stone medallion rings.
                    for (int depth = 1; depth <= SUPPORT_DEPTH; depth++) {
                        int y = floorY - depth;
                        placed += set(world, x, y, z, supportMaterial(depth, hash, deepslateBrick, deepslateTile), worldMinY);
                    }
                    placed += set(world, x, floorY, z, fightFloorMaterial(dx, dz, dist, hash, floorPalette), worldMinY);
                    for (int y = floorY + 1; y <= wallTop; y++) {
                        placed += set(world, x, y, z, air, worldMinY);
                    }
                } else if (dist <= RIM_RADIUS + 0.0001D) {
                    // Obsidian border.
                    for (int depth = 1; depth <= SUPPORT_DEPTH; depth++) {
                        placed += set(world, x, floorY - depth, z, supportMaterial(depth, hash, deepslateBrick, deepslateTile), worldMinY);
                    }
                    placed += set(world, x, floorY, z, obsidian, worldMinY);
                    for (int y = floorY + 1; y <= wallTop; y++) {
                        placed += set(world, x, y, z, air, worldMinY);
                    }
                } else if (dist <= GLASS_RADIUS + 0.0001D) {
                    // Red stained glass barrier with a stone plinth.
                    for (int depth = 1; depth <= SUPPORT_DEPTH; depth++) {
                        placed += set(world, x, floorY - depth, z, supportMaterial(depth, hash, deepslateBrick, deepslateTile), worldMinY);
                    }
                    placed += set(world, x, floorY, z, brickLike(hash, deepslateBrick), worldMinY);
                    placed += set(world, x, floorY + 1, z, brickLike(hash, deepslateBrick), worldMinY);
                    placed += set(world, x, floorY + 2, z, brickLike(hash, deepslateBrick), worldMinY);
                    for (int y = floorY + 3; y <= wallTop; y++) {
                        placed += set(world, x, y, z, glass, worldMinY);
                    }
                } else if (dist <= WALK_RADIUS + 0.0001D) {
                    // Raised spectator gallery (top at floorY + 2, so players stand at floorY + 3).
                    for (int depth = 1; depth <= SUPPORT_DEPTH; depth++) {
                        placed += set(world, x, floorY - depth, z, supportMaterial(depth, hash, deepslateBrick, deepslateTile), worldMinY);
                    }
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
        return new Result(wallHeight, floorY, placed);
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

    private static Material supportMaterial(int depth, int hash, Material deepslateBrick, Material deepslateTile) {
        switch (depth) {
            case 1:
                return pick(new Material[]{
                        Compat.material("stone", "stone"),
                        Compat.material("andesite", "stone"),
                        Compat.material("cobblestone", "stone"),
                        Compat.material("deepslate", "stone")
                }, new int[]{5, 3, 2, 2}, hash);
            case 2:
                return pick(new Material[]{
                        Compat.material("stone", "stone"),
                        Compat.material("deepslate", "stone")
                }, new int[]{3, 1}, hash >>> 3);
            case 3:
                return hash % 4 == 0 ? deepslateBrick : Compat.material("deepslate", "stone", "stone");
            default:
                return Compat.material("stone", "stone");
        }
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

    /** Suggested floor Y for auto-generated arenas (top floor block at the local surface). */
    public static int suggestFloorY(World world, int centerX, int centerZ, int wallHeight) {
        int surface = world.getHighestBlockYAt(centerX, centerZ);
        int minFloor = Compat.worldMinY(world) + 2;
        int maxFloor = world.getMaxHeight() - wallHeight - 2;
        if (surface > maxFloor) {
            surface = maxFloor;
        }
        return Math.max(minFloor, surface);
    }
}
