package dev.ash.ruboot;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.NoSuchAlgorithmException;

final class DiscData {
    static void require(File file, String hash) throws IOException, NoSuchAlgorithmException {
        if (!file.isFile()) throw new IOException(Lang.t("Не найден ", "Not found: ") + file.getName());
        if (!GameData.digest(file).equals(hash))
            throw new IOException(Lang.t("Неверная версия ", "Wrong version of ") + file.getName());
    }

    /** The title update: a patch of the executable and the files it replaces. */
    static void extract(Edition.Source source, File dest) throws IOException, NoSuchAlgorithmException {
        Edition edition = source.edition;
        java.util.Map<String, byte[]> files = Stfs.read(source.update);
        write(files, "default.xexp", new File(dest, "game/default.xexp"), edition.patchHash);
        for (int i = 0; i < edition.names.length; ++i) {
            String name = edition.names[i];
            if (name.startsWith("update/"))
                write(files, name.substring("update/".length()), new File(dest, name), edition.hashes[i]);
        }
    }

    private static void write(java.util.Map<String, byte[]> files, String name, File target, String hash)
            throws IOException, NoSuchAlgorithmException {
        byte[] data = files.get(name);
        if (data == null) throw new IOException(Lang.t("В обновлении нет ", "The title update has no ") + name);
        write(new ByteArrayInputStream(data), target, data.length, hash);
    }

    static void prepare(Edition.Source source, File dest, File user, InputStream shaders, boolean dlc,
                        java.util.function.Consumer<String> progress) throws Exception {
        Edition edition = source.edition;
        extract(source, dest);
        for (int i = 0; i < edition.names.length; ++i) {
            String name = edition.names[i];
            if (name.startsWith("update/")) continue;
            File target = new File(dest, name);
            if (name.startsWith("shaders/")) {
                write(shaders, target, edition.sizes[i], edition.hashes[i]);
                continue;
            }
            File original = new File(source.disc, name.substring("game/".length()));
            boolean exe = name.equals("game/default.xex");
            long size = exe ? edition.exeSize : edition.sizes[i];
            if (!original.isFile() || original.length() != size)
                throw new IOException(Lang.t("Проверьте файл ", "Check the file ") + original.getName());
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
            progress.accept(Lang.t("Подготовка ", "Preparing ") + (i + 1) + "/" + edition.names.length + "  " + original.getName());
            try (InputStream input = new FileInputStream(original)) {
                write(input, target, size, edition.exeHash);
            }
        }
        File pending = new File(dest, "pending");
        Files.createDirectories(pending.toPath());
        File storage = new File(user, "0000000000000000/45410822");
        switchDlc(storage, pending, dlc);
        if (source.addons != null) for (String entry : GameFiles.dlc) {
            String[] fields = entry.split(":");
            String name = fields[0];
            if (!dlc && vehiclePack(name)) continue;
            File input = new File(source.addons, name);
            if (!input.isFile()) continue;
            if (new File(storage, "00000002/" + name).isDirectory()
                    && new File(storage, "Headers/00000002/" + name + ".header").length() > 0) continue;
            progress.accept(Lang.t("Подготовка DLC ", "Preparing DLC ") + name.substring(0, 6));
            try (InputStream stream = new FileInputStream(input)) {
                write(stream, new File(pending, name), Long.parseLong(fields[1]), fields[2]);
            }
        }
    }

    // Only the seven vehicle unlocks. Removing the track/content update
    // makes existing careers fail the game's version check.
    static boolean vehiclePack(String id) {
        switch (id.substring(0, 6)) {
            case "1A802F": case "A085DF": case "A5DC2B": // sport, tuner, muscle
            case "77DAC7": case "A475B1": // Booster Pack bundles
            case "2BB939": case "7AD49F": // Veyron and McLaren F1
                return true;
            default: return false;
        }
    }

    // ReX enumerates installed Marketplace content even if the source is absent.
    // Move only indexed packages, never saves. A retry resumes an interrupted switch.
    static void switchDlc(File storage, File pending, boolean enabled) throws IOException {
        for (String entry : GameFiles.dlc) {
            String name = entry.split(":")[0];
            boolean mount = enabled || !vehiclePack(name);
            toggle(new File(storage, "00000002/" + name), mount);
            toggle(new File(storage, "Headers/00000002/" + name + ".header"), mount);
            toggle(new File(pending, name), mount);
        }
    }

    private static void toggle(File active, boolean enabled) throws IOException {
        File dir = active.getParentFile();
        File hidden = new File(new File(dir.getParentFile(), dir.getName() + "-disabled"), active.getName());
        File from = enabled ? hidden : active, to = enabled ? active : hidden;
        if (!from.exists()) return;
        if (to.exists()) throw new IOException(Lang.t("Конфликт DLC: ", "DLC conflict: ") + active.getName());
        Files.createDirectories(to.getParentFile().toPath());
        Files.move(from.toPath(), to.toPath());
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
                    if (n < 0) throw new IOException(Lang.t("Неполный файл ", "Incomplete file ") + file.getName());
                    out.write(buffer, 0, n);
                    left -= n;
                }
                if (in.read() != -1) throw new IOException(Lang.t("Лишние данные ", "Extra data in ") + file.getName());
            }
            if (hash != null) require(tmp, hash);
            Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE,
                       StandardCopyOption.REPLACE_EXISTING);
        } finally {
            tmp.delete();
        }
    }
}
