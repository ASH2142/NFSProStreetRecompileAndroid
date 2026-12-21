package dev.ash.ruboot;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.NoSuchAlgorithmException;

final class DiscData {
    static final String TU = "NFSProStreetRussianTU2/Cache/TU_12K2212_0000020000000.00000000000GG";
    static final String XEX = "NFSPS/default.xex";

    static void require(File file, String hash) throws IOException, NoSuchAlgorithmException {
        if (!file.isFile()) throw new IOException("Не найден " + file.getName());
        if (!GameData.digest(file).equals(hash))
            throw new IOException("Неверная версия " + file.getName());
    }

    // These contiguous ranges apply only to the exact RU TU2 container below.
    static void extract(File source, File dest) throws IOException, NoSuchAlgorithmException {
        require(new File(source, XEX), "3ef1301e781b19b4881fd29aff85ffcdccfdca30f81189994b30b0050183f7c4");
        File container = new File(source, TU);
        require(container, "5ac2e6305eaf0967c348593905ae2be3946826a604e1919ec94ff6e6dd4dfd2e");
        try (RandomAccessFile tu = new RandomAccessFile(container, "r")) {
            byte[] patch = new byte[1157120];
            tu.seek(499712);
            tu.readFully(patch, 0, 245760);
            tu.seek(753664);
            tu.readFully(patch, 245760, 696320);
            tu.seek(1454080);
            tu.readFully(patch, 942080, 215040);
            write(new ByteArrayInputStream(patch), new File(dest, "game/default.xexp"),
                  patch.length, "fc50b9d717f9895779cdad4a5d604d0114b08eecf85ac97045301d6924d82ad5");
            for (int i = 0; i < GameFiles.names.length; ++i) {
                String name = GameFiles.names[i];
                int offset;
                switch (name) {
                    case "update/50BOOST.BIN": offset = 53248; break;
                    case "update/NAMES.HOO": offset = 1671168; break;
                    case "update/ZDIR.BIN": offset = 1675264; break;
                    default: continue;
                }
                tu.seek(offset);
                byte[] bytes = new byte[Math.toIntExact(GameFiles.sizes[i])];
                tu.readFully(bytes);
                try (InputStream input = new ByteArrayInputStream(bytes)) {
                    write(input, new File(dest, name), bytes.length, GameFiles.hashes[i]);
                }
            }
        }
    }

    static void prepare(File source, File dest, InputStream shaders,
                        java.util.function.Consumer<String> progress) throws Exception {
        extract(source, dest);
        for (int i = 0; i < GameFiles.names.length; ++i) {
            String name = GameFiles.names[i];
            if (name.startsWith("update/")) continue;
            File target = new File(dest, name);
            if (name.startsWith("shaders/")) {
                write(shaders, target, GameFiles.sizes[i], GameFiles.hashes[i]);
                continue;
            }
            File original = new File(source, "NFSPS/" + name.substring("game/".length()));
            boolean exe = name.equals("game/default.xex");
            long size = exe ? 4820992L : GameFiles.sizes[i];
            if (!original.isFile() || original.length() != size)
                throw new IOException("Проверь " + original.getName());
            if (!exe) {
                // ReX uses dirent.d_type to identify directories. Link only leaf files.
                Files.createDirectories(target.getParentFile().toPath());
                java.nio.file.Path link = target.toPath();
                java.nio.file.Path path = original.toPath().toAbsolutePath();
                if (Files.isSymbolicLink(link) && !Files.readSymbolicLink(link).equals(path))
                    Files.delete(link);
                if (!Files.isSymbolicLink(link)) Files.createSymbolicLink(link, path);
                continue;
            }
            progress.accept("Подготовка " + (i + 1) + "/" + GameFiles.names.length + "  " + original.getName());
            try (InputStream input = new FileInputStream(original)) {
                write(input, target, size,
                    "3ef1301e781b19b4881fd29aff85ffcdccfdca30f81189994b30b0050183f7c4");
            }
        }
        File pending = new File(dest, "pending");
        Files.createDirectories(pending.toPath());
        File storage = new File(dest.getParentFile(), "user/0000000000000000/45410822");
        for (String entry : GameFiles.dlc) {
            String[] fields = entry.split(":");
            String name = fields[0];
            File input = new File(source, "45410822/00000002/" + name);
            if (!input.isFile()) continue;
            if (new File(storage, "00000002/" + name).isDirectory()
                    && new File(storage, "Headers/00000002/" + name + ".header").length() > 0) continue;
            progress.accept("Подготовка DLC " + name.substring(0, 6));
            try (InputStream stream = new FileInputStream(input)) {
                write(stream, new File(pending, name), Long.parseLong(fields[1]), fields[2]);
            }
        }
    }

    // The old importer generated only regular files in prepared/game.
    // Keep originals, changed files, links and all profile data untouched.
    static long reclaim(File files, File disc) throws Exception {
        File legacy = new File(files, "prepared");
        long freed = 0;
        for (String name : GameFiles.names) {
            if (!name.startsWith("game/NFS/") && !name.startsWith("game/Movies/")) continue;
            File old = new File(legacy, name);
            File link = new File(disc, name);
            if (!Files.isRegularFile(old.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS)
                    || Files.isSymbolicLink(legacy.toPath()) || Files.isSymbolicLink(new File(legacy, "game").toPath())
                    || Files.isSymbolicLink(old.getParentFile().toPath())
                    || !Files.isSymbolicLink(link.toPath()) || !link.isFile()) continue;
            long bytes = old.length();
            if (bytes == link.length() && GameData.digest(old).equals(GameData.digest(link))
                    && old.delete()) freed += bytes;
        }
        return freed;
    }

    static void write(InputStream in, File file, long size, String hash)
            throws IOException, NoSuchAlgorithmException {
        File dir = file.getParentFile();
        Files.createDirectories(dir.toPath());
        File tmp = File.createTempFile("import-", ".tmp", dir);
        try {
            try (OutputStream out = new FileOutputStream(tmp)) {
                byte[] buffer = new byte[262144];
                for (long left = size; left > 0;) {
                    int n = in.read(buffer, 0, (int)Math.min(left, buffer.length));
                    if (n < 0) throw new IOException("Неполный файл " + file.getName());
                    out.write(buffer, 0, n);
                    left -= n;
                }
                if (in.read() != -1) throw new IOException("Лишние данные " + file.getName());
            }
            if (hash != null) require(tmp, hash);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                       StandardCopyOption.REPLACE_EXISTING);
        } finally {
            tmp.delete();
        }
    }
}
