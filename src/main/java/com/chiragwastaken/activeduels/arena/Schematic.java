package com.chiragwastaken.activeduels.arena;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * ActiveDuels' own compact schematic format (.adschem, GZIP). No WorldEdit needed.
 *
 * <p>Each palette entry stores the full block-data string and a plain-material fallback. When a
 * schematic built on a newer server is pasted on an older one (or vice versa), properties that no
 * longer parse fall back gracefully to the base material.</p>
 */
public final class Schematic {
    private static final int MAGIC = 0x41445331; // ADS1
    private static final int FORMAT_VERSION = 1;
    private static final int MAX_VOLUME = 4_000_000;

    public static final class PaletteEntry {
        public final String state;
        public final String fallback;

        public PaletteEntry(String state, String fallback) {
            this.state = state;
            this.fallback = fallback;
        }
    }

    private final String name;
    private final String createdBy;
    private final long createdAt;
    private final int width;
    private final int height;
    private final int length;
    private final List<PaletteEntry> palette;
    private final int[] indices;

    private Schematic(String name, String createdBy, long createdAt, int width, int height, int length,
                      List<PaletteEntry> palette, int[] indices) {
        this.name = name;
        this.createdBy = createdBy;
        this.createdAt = createdAt;
        this.width = width;
        this.height = height;
        this.length = length;
        this.palette = palette;
        this.indices = indices;
    }

    public static Schematic capture(World world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ,
                                    String name, String createdBy) {
        int width = maxX - minX + 1;
        int height = maxY - minY + 1;
        int length = maxZ - minZ + 1;
        if (width <= 0 || height <= 0 || length <= 0) {
            throw new IllegalArgumentException("Empty selection");
        }
        long volume = (long) width * height * length;
        if (volume > MAX_VOLUME) {
            throw new IllegalArgumentException("Selection is too large (" + volume + " blocks)");
        }
        Map<String, Integer> paletteIndex = new HashMap<String, Integer>();
        List<PaletteEntry> palette = new ArrayList<PaletteEntry>();
        int[] indices = new int[(int) volume];
        int cursor = 0;
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++) {
                    Block block = world.getBlockAt(minX + x, minY + y, minZ + z);
                    BlockData data = block.getBlockData();
                    String state = data.getAsString();
                    String fallback = data.getMaterial().name();
                    String key = state + "|" + fallback;
                    Integer index = paletteIndex.get(key);
                    if (index == null) {
                        index = palette.size();
                        paletteIndex.put(key, index);
                        palette.add(new PaletteEntry(state, fallback));
                    }
                    indices[cursor++] = index;
                }
            }
        }
        return new Schematic(name, createdBy, System.currentTimeMillis(), width, height, length, palette, indices);
    }

    public void save(File target) throws IOException {
        File parent = target.getParentFile();
        if (parent != null && !parent.exists()) {
            parent.mkdirs();
        }
        File temp = new File(target.getAbsolutePath() + ".tmp");
        try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(new GZIPOutputStream(new FileOutputStream(temp))))) {
            out.writeInt(MAGIC);
            out.writeShort(FORMAT_VERSION);
            out.writeUTF(name == null ? "" : name);
            out.writeUTF(createdBy == null ? "" : createdBy);
            out.writeLong(createdAt);
            out.writeInt(width);
            out.writeInt(height);
            out.writeInt(length);
            out.writeInt(palette.size());
            for (PaletteEntry entry : palette) {
                out.writeUTF(entry.state);
                out.writeUTF(entry.fallback);
            }
            out.writeInt(indices.length);
            for (int index : indices) {
                out.writeInt(index);
            }
        }
        if (target.exists() && !target.delete()) {
            // Windows can refuse to overwrite an open file; fall back to replacing after deleting temp.
            throw new IOException("Could not replace " + target.getName());
        }
        if (!temp.renameTo(target)) {
            throw new IOException("Could not move temporary schematic into place");
        }
    }

    public static Schematic load(File source) throws IOException {
        if (source == null || !source.isFile()) {
            throw new IOException("Schematic file not found");
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(new FileInputStream(source))))) {
            int magic = in.readInt();
            if (magic != MAGIC) {
                throw new IOException("Not an ActiveDuels schematic");
            }
            int version = in.readUnsignedShort();
            if (version > FORMAT_VERSION) {
                throw new IOException("Unsupported schematic version " + version);
            }
            String name = in.readUTF();
            String createdBy = in.readUTF();
            long createdAt = in.readLong();
            int width = in.readInt();
            int height = in.readInt();
            int length = in.readInt();
            long volume = (long) width * height * length;
            if (width <= 0 || height <= 0 || length <= 0 || volume > MAX_VOLUME) {
                throw new IOException("Invalid schematic dimensions");
            }
            int paletteSize = in.readInt();
            if (paletteSize <= 0 || paletteSize > 100_000) {
                throw new IOException("Invalid palette");
            }
            List<PaletteEntry> palette = new ArrayList<PaletteEntry>(paletteSize);
            for (int i = 0; i < paletteSize; i++) {
                String state = in.readUTF();
                String fallback = in.readUTF();
                palette.add(new PaletteEntry(state, fallback));
            }
            int count = in.readInt();
            if (count != (int) volume) {
                throw new IOException("Invalid block count");
            }
            int[] indices = new int[count];
            for (int i = 0; i < count; i++) {
                int index = in.readInt();
                if (index < 0 || index >= paletteSize) {
                    throw new IOException("Invalid palette index");
                }
                indices[i] = index;
            }
            return new Schematic(name, createdBy, createdAt, width, height, length, palette, indices);
        }
    }

    /** Pastes at the given minimum corner. Returns the number of non-air blocks that were placed. */
    public int place(World world, int originX, int originY, int originZ) {
        BlockData[] parsed = new BlockData[palette.size()];
        for (int i = 0; i < palette.size(); i++) {
            parsed[i] = parseData(world, palette.get(i));
        }
        int placed = 0;
        int cursor = 0;
        for (int y = 0; y < height; y++) {
            for (int z = 0; z < length; z++) {
                for (int x = 0; x < width; x++) {
                    BlockData data = parsed[indices[cursor++]];
                    if (data == null) {
                        continue;
                    }
                    try {
                        Block block = world.getBlockAt(originX + x, originY + y, originZ + z);
                        if (block.getY() < 0 || block.getY() >= world.getMaxHeight()) {
                            continue;
                        }
                        block.setBlockData(data, false);
                        if (!isAir(data)) {
                            placed++;
                        }
                    } catch (Throwable ignored) {
                        // Skip single blocks outside the world or rejected by the server.
                    }
                }
            }
        }
        return placed;
    }

    private static boolean isAir(BlockData data) {
        try {
            return data.getMaterial() == Material.AIR;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static BlockData parseData(World world, PaletteEntry entry) {
        try {
            return Bukkit.createBlockData(entry.state);
        } catch (Throwable ignored) {
        }
        try {
            String normalized = entry.fallback.toLowerCase();
            if (!normalized.contains(":")) {
                normalized = "minecraft:" + normalized;
            }
            return Bukkit.createBlockData(normalized);
        } catch (Throwable ignored) {
        }
        try {
            Material material = Material.matchMaterial(entry.fallback);
            if (material != null && !com.chiragwastaken.activeduels.util.Compat.isAir(material)) {
                return material.createBlockData();
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    public String getName() {
        return name;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getLength() {
        return length;
    }

    public int getVolume() {
        return indices.length;
    }

    public int getPaletteSize() {
        return palette.size();
    }
}
