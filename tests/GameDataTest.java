package dev.ash.ruboot;

import java.io.File;
import java.nio.file.Files;

public class GameDataTest {
    public static void main(String[] args) throws Exception {
        File base = new File(args[0]);
        File internal = new File(base, "internal");
        File external = new File(base, "external");
        File data = GameData.select(internal, external);
        assert data.equals(new File(external, "ProStreet"));
        assert GameData.check(data).contains("game/default.xex");
        assert new File(data, "game/Movies").isDirectory();
        new File(internal, "game").mkdirs();
        new File(internal, "game/default.xex").createNewFile();
        assert GameData.select(internal, external).equals(internal);
        File exe = new File(data, "game/default.xex");
        exe.createNewFile();
        assert GameData.select(internal, external).equals(data);
        assert GameData.check(data).contains("размер");
        Files.write(exe.toPath(), new byte[(int) GameFiles.sizes[0]]);
        assert GameData.check(data).contains("Несовместимая");
        File valid = new File(args[1]);
        assert GameData.check(valid) == null;
        File cache = new File(base, "cache");
        assert cache.mkdir();
        File staged = GameModule.stage(valid, cache);
        assert GameData.digest(staged).equals(GameFiles.moduleHash);
        File bad = new File(data, "modules/libprostreet_ru.so");
        try (java.io.RandomAccessFile file = new java.io.RandomAccessFile(bad, "rw")) {
            file.setLength(GameFiles.moduleSize);
        }
        try {
            GameModule.stage(data, cache);
            throw new AssertionError("Accepted invalid module");
        } catch (java.io.IOException expected) {
            assert expected.getMessage().contains("SHA-256");
        }
        assert GameData.digest(staged).equals(GameFiles.moduleHash);
        assert cache.list().length == 1;
    }
}
