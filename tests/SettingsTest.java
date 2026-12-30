package dev.ash.ruboot;

import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;

public class SettingsTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    static InputStream zip(String... parts) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream z = new ZipOutputStream(bytes)) {
            for (int i = 0; i < parts.length; i += 2) {
                z.putNextEntry(new ZipEntry(parts[i]));
                z.write(parts[i + 1].getBytes("UTF-8"));
            }
        }
        return new ByteArrayInputStream(bytes.toByteArray());
    }

    public static void main(String[] args) throws Exception {
        check(Settings.driver("auto", "SM8250", true).equals("turnip"), "RP5 keeps Turnip");
        check(Settings.driver("auto", "SM8750", true).equals("system"), "Elite keeps system");
        check(Settings.driver("auto", "MT6891", false).equals("system"), "Mali cannot use Turnip");
        check(Settings.driver("system", "SM6225", true).equals("system"), "explicit choice");
        check(Settings.output(0, 2352, 1080) == null && Settings.output(1080, 1920, 1080) == null, "native");
        int[] s = Settings.output(720, 1080, 2352);
        check(s[0] == 1568 && s[1] == 720, "720 lines keep the shape");
        check(Settings.config(75, "fsr", "system", false)
                .equals("driver=system\nru_resolution=75\npresent_effect=fsr\nru_weak=0\n"), "config");
        check(Settings.config(50, "bilinear", "system", true).endsWith("\nru_weak=7\n"), "slow device");

        File home = new File("/storage/emulated/0");
        check(Settings.fromTree("primary:Games/PS", home).equals(new File(home, "Games/PS")), "primary");
        check(Settings.fromTree("1A2B-3C4D:PS", home).getPath().equals("/storage/1A2B-3C4D/PS"), "SD card");
        check(Settings.fromTree("msd:42", home) == null && Settings.fromTree("x", home) == null, "no path");

        File base = Files.createTempDirectory("settings").toFile();

        Lang.set(null, new java.util.Locale("ru", "RU"));
        check(Lang.t("да", "yes").equals("да"), "Russian system");
        Lang.set(null, new java.util.Locale("de", "DE"));
        check(Lang.t("да", "yes").equals("yes"), "other systems get English");
        Lang.set("ru", java.util.Locale.ENGLISH);
        check(!Lang.english, "the choice wins");

        File root = new File(base, "drivers");
        String name = Drivers.add(root, zip("a/../../x.so", "1", "meta.json",
                "{\"name\": \"Turnip v26 R9\", \"libraryName\": \"x.so\"}", "readme.txt", "no"));
        check(name.equals("Turnip_v26_R9") && Drivers.list(root).get(name).endsWith("/x.so"), "driver");
        check(!new File(base, "x.so").exists() && !new File(root, name + "/readme.txt").exists(), "flat");
        Drivers.add(root, zip("x.so", "2", "meta.json", "{\"name\":\"Turnip v26 R9\",\"libraryName\":\"x.so\"}"));
        check(Drivers.list(root).size() == 1, "replaced");
        try {
            Drivers.add(root, zip("meta.json", "{\"libraryName\":\"../y.so\"}", "y.so", "1"));
            check(false, "path in libraryName");
        } catch (IOException expected) {}
        check(Drivers.list(root).size() == 1, "failed import leaves nothing");
        try {
            Drivers.add(root, zip("meta.json", "{\"name\":\"P\",\"libraryName\":\"y.so\"}", "y.so", "\0libz.so.1\0"));
            check(false, "missing library accepted");
        } catch (Drivers.Incomplete e) {
            check(e.getMessage().equals("libz.so.1") && Drivers.list(root).size() == 1, "missing library named");
        }
        System.out.println("PASS");
    }
}
