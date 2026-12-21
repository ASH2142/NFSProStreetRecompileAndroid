package dev.ash.ruboot;

import java.io.*;
import java.security.*;

final class GameData {
    static File select(File internal, File external) {
        if (external == null) return internal;
        File root = new File(external, "ProStreet");
        return new File(internal, "game/default.xex").isFile()
                && !new File(root, "game/default.xex").exists() ? internal : root;
    }

    static String check(File root) {
        for (String folder : new String[]{"game/NFS", "game/Movies", "update", "shaders", "modules"}) {
            File dir = new File(root, folder);
            if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory())
                return "Не удалось создать " + folder;
        }
        try {
            for (int i = 0; i < GameFiles.names.length; ++i) {
                String name = GameFiles.names[i];
                File file = new File(root, name);
                if (!file.isFile() || !file.canRead()) return "Нет доступа к файлу " + name;
                if (file.length() != GameFiles.sizes[i]) return "Проверь размер файла " + name;
                if (GameFiles.hashes[i] != null && !GameFiles.hashes[i].equals(digest(file)))
                    return "Несовместимая версия " + name;
            }
        } catch (IOException | NoSuchAlgorithmException e) {
            return "Ошибка чтения данных. Заверши копирование и повтори проверку.";
        }
        return null;
    }

    static String digest(File file) throws IOException, NoSuchAlgorithmException {
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new FileInputStream(file)) {
            byte[] buf = new byte[65536];
            for (int n; (n = input.read(buf)) != -1;) sha.update(buf, 0, n);
        }
        StringBuilder out = new StringBuilder();
        for (byte b : sha.digest()) out.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        return out.toString();
    }
}
