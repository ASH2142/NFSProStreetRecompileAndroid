package dev.ash.ruboot;

import java.io.*;
import java.util.*;

/** Reads files from an Xbox 360 title update package (STFS, read-only layout). */
final class Stfs {
    private static final int BLOCK = 4096, GROUP = 0xAA;

    /** Media ID of a package for this game, or 0. */
    static int media(File file) {
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            byte[] magic = new byte[4];
            in.readFully(magic);
            String type = new String(magic, "US-ASCII");
            if (!type.equals("LIVE") && !type.equals("PIRS") && !type.equals("CON ")) return 0;
            in.seek(0x344);
            if (in.readInt() != 0x000B0000) return 0; // a title update
            in.seek(0x360);
            if (in.readInt() != 0x45410822) return 0;
            in.seek(0x354);
            return in.readInt();
        } catch (IOException e) { return 0; }
    }

    /** File position of a data block, after the hash tables that precede it. */
    static long position(int block) {
        long tables = block / GROUP + 1 + (block >= GROUP ? block / (GROUP * GROUP) + 1 : 0);
        return 0xB000 + BLOCK * (block + tables);
    }

    /** All files in the root of the package. Callers check their contents by hash. */
    static Map<String, byte[]> read(File file) throws IOException {
        Map<String, byte[]> out = new HashMap<>();
        try (RandomAccessFile in = new RandomAccessFile(file, "r")) {
            in.seek(0x37C);
            int tableBlocks = in.readUnsignedByte() | in.readUnsignedByte() << 8;
            int tableAt = int24(in);
            if (tableBlocks < 1 || tableBlocks > 16) throw new IOException("STFS");
            byte[] entry = new byte[64];
            for (int t = 0; t < tableBlocks; ++t)
                for (int i = 0; i < BLOCK / 64; ++i) {
                    in.seek(position(tableAt + t) + i * 64);
                    in.readFully(entry);
                    int length = entry[0x28] & 0x3F;
                    if (length == 0 || (entry[0x28] & 0x80) != 0) continue; // empty or a folder
                    int start = entry[0x2F] & 255 | (entry[0x30] & 255) << 8 | (entry[0x31] & 255) << 16;
                    int size = java.nio.ByteBuffer.wrap(entry, 0x34, 4).getInt();
                    if (length > 0x28 || size < 0 || size > file.length()) throw new IOException("STFS");
                    byte[] data = new byte[size];
                    for (int at = 0, block = start; at < size; at += BLOCK, ++block) {
                        in.seek(position(block));
                        in.readFully(data, at, Math.min(BLOCK, size - at));
                    }
                    out.put(new String(entry, 0, length, "US-ASCII"), data);
                }
        }
        return out;
    }

    private static int int24(RandomAccessFile in) throws IOException {
        return in.readUnsignedByte() | in.readUnsignedByte() << 8 | in.readUnsignedByte() << 16;
    }
}
