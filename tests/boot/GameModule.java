package dev.ash.ruboot;

import java.io.*;
import java.nio.file.*;
import java.security.NoSuchAlgorithmException;

final class GameModule {
    static File stage(File root, File cache) throws IOException, NoSuchAlgorithmException {
        File source = new File(root, "modules/libprostreet_ru.so");
        if (!source.isFile() || source.length() != GameFiles.moduleSize)
            throw new IOException("Проверь файл modules/libprostreet_ru.so");
        File tmp = File.createTempFile("module-", ".tmp", cache);
        try {
            try (InputStream in = new FileInputStream(source);
                 OutputStream out = new FileOutputStream(tmp)) {
                if (!tmp.setReadOnly()) throw new IOException("Ошибка защиты модуля");
                byte[] buf = new byte[131072];
                long left = GameFiles.moduleSize;
                while (left > 0) {
                    int n = in.read(buf, 0, (int)Math.min(left, buf.length));
                    if (n < 0) throw new EOFException("Неполный модуль");
                    out.write(buf, 0, n);
                    left -= n;
                }
                if (in.read() != -1) throw new IOException("Неверный размер модуля");
            }
            if (!GameFiles.moduleHash.equals(GameData.digest(tmp)))
                throw new IOException("SHA-256 не совпадает. Нужен модуль из той же сборки, что и APK.");
            File target = new File(cache, "libprostreet_ru.so");
            Files.move(tmp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE,
                       StandardCopyOption.REPLACE_EXISTING);
            return target;
        } finally {
            tmp.delete();
        }
    }
}
