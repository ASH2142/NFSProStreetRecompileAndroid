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
        assert GameData.check(new File(args[1])) == null;
    }
}
