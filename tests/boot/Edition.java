package dev.ash.ruboot;

import java.io.*;

/** The two supported versions of the game, and how to find one in a folder. */
enum Edition {
    RU(0x711A72AA, "ru_boot", "mobile.nfsp", "disc-v3", "user", 4820992L,
       "3ef1301e781b19b4881fd29aff85ffcdccfdca30f81189994b30b0050183f7c4",
       "fc50b9d717f9895779cdad4a5d604d0114b08eecf85ac97045301d6924d82ad5",
       GameFiles.names, GameFiles.sizes, GameFiles.hashes),
    US(0x23801945, "us_boot", "mobile-us.nfsp", "disc-us", "user-us", 4812800L,
       "4f8b623a2a1ed06555b57da4e70411574ac962bce4b81bb100629ecc518275c2",
       "f3a44d929f0c6db239d0d22f6f64260fc89e508cbccf67f2629ca156009846f6",
       GameFiles.usNames, GameFiles.usSizes, GameFiles.usHashes);

    static final String TU = "TU_12K2212_0000020000000.00000000000GG";

    final int media;
    /** Native library, shader asset, folder with prepared files, folder with saves. */
    final String library, shaders, disc, user;
    /** The executable on the disc and its patch in the title update. */
    final long exeSize;
    final String exeHash, patchHash;
    final String[] names, hashes;
    final long[] sizes;

    Edition(int media, String library, String shaders, String disc, String user, long exeSize,
            String exeHash, String patchHash, String[] names, long[] sizes, String[] hashes) {
        this.media = media;
        this.library = library;
        this.shaders = shaders;
        this.disc = disc;
        this.user = user;
        this.exeSize = exeSize;
        this.exeHash = exeHash;
        this.patchHash = patchHash;
        this.names = names;
        this.sizes = sizes;
        this.hashes = hashes;
    }

    /** A game folder: files of the disc, its title update and add-ons. */
    static final class Source {
        File disc, update, addons;
        Edition edition; // null for an unknown version
        int media;

        /** What is wrong with the folder, or null. */
        String problem() {
            if (edition == null) return Lang.t("Эта версия игры не поддерживается",
                    "This version of the game is not supported")
                    + String.format(" (Media ID %08X)", media);
            if (update == null) return Lang.t("Не найдено обновление TU2", "Title update TU2 not found");
            return null;
        }
    }

    /** Looks for default.xex in the folder itself, in NFSPS and next to them. Null if there is none. */
    static Source find(File picked) {
        File parent = picked.getParentFile();
        File[] places = {picked, new File(picked, "NFSPS"), new File(picked, "game"),
                new File(picked, "game/NFSPS"), new File(picked, "ProStreet/game"),
                new File(picked, "ProStreet/game/NFSPS"),
                parent == null ? picked : parent,
                parent == null ? picked : new File(parent, "NFSPS")};
        for (File place : places) {
            File exe = new File(place, "default.xex");
            if (!exe.isFile()) continue;
            Source s = new Source();
            s.disc = place;
            s.media = media(exe);
            for (Edition e : values()) if (e.media == s.media && e.names.length > 0) s.edition = e;
            File above = place.getParentFile();
            for (File root : above == null ? new File[]{place} : new File[]{place, above}) {
                File addons = new File(root, "45410822/00000002");
                if (s.addons == null && addons.isDirectory()) s.addons = addons;
                for (File folder : new File[]{new File(root, "45410822/000B0000"),
                        new File(root, "NFSProStreetRussianTU2/Cache")}) {
                    File[] files = folder.listFiles();
                    if (files != null) for (File f : files)
                        if (s.update == null && f.isFile() && Stfs.media(f) == s.media) s.update = f;
                }
            }
            return s;
        }
        return null;
    }

    /** Media ID from the header of an executable, or 0. */
    static int media(File exe) {
        try (RandomAccessFile in = new RandomAccessFile(exe, "r")) {
            if (in.readInt() != 0x58455832) return 0; // XEX2
            in.seek(0x14);
            int count = Math.min(in.readInt(), 64);
            for (int i = 0; i < count; ++i) {
                in.seek(0x18 + 8 * i);
                if (in.readInt() != 0x40006) continue; // execution info
                in.seek(in.readInt() & 0xffffffffL);
                return in.readInt();
            }
        } catch (IOException e) { /* unreadable */ }
        return 0;
    }
}
