package dev.ash.ruboot;

import java.io.File;
import java.nio.file.Files;

public class DiscDataTest {
    public static void main(String[] args) throws Exception {
        File output = Files.createTempDirectory("tu2-test").toFile();
        DiscData.extract(new File("game"), output);
        for (String file : new String[]{"50BOOST.BIN", "NAMES.HOO", "ZDIR.BIN"}) {
            File actual = new File(output, "update/" + file);
            assert GameData.digest(actual).equals(GameData.digest(
                new File("private/711A72AA/update", file)));
            Files.delete(actual.toPath());
        }
        Files.delete(new File(output, "update").toPath());
        File patch = new File(output, "game/default.xexp");
        assert GameData.digest(patch).equals(GameData.digest(new File("private/711A72AA/inputs/default.xexp")));
        Files.delete(patch.toPath());
        Files.delete(patch.getParentFile().toPath());
        File old = new File(output, "prepared/game/NFS/NAMES.HOO");
        File original = new File(output, "original");
        File current = new File(output, "disc-v3");
        File link = new File(current, "game/NFS/NAMES.HOO");
        Files.createDirectories(old.getParentFile().toPath());
        Files.createDirectories(link.getParentFile().toPath());
        Files.write(original.toPath(), new byte[]{1, 2});
        Files.createSymbolicLink(link.toPath(), original.toPath());
        Files.write(old.toPath(), new byte[]{2, 1});
        assert DiscData.reclaim(output, current) == 0;
        assert old.isFile();
        Files.write(old.toPath(), new byte[]{1, 2});
        assert DiscData.reclaim(output, current) == 2;
        assert !old.exists() && link.isFile() && original.isFile();
        assert DiscData.reclaim(output, current) == 0;
        Files.delete(link.toPath());
        Files.delete(original.toPath());
        for (File root : new File[]{current, new File(output, "prepared")}) {
            Files.delete(new File(root, "game/NFS").toPath());
            Files.delete(new File(root, "game").toPath());
            Files.delete(root.toPath());
        }
        Files.delete(output.toPath());
    }
}
