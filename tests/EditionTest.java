package dev.ash.ruboot;

import java.io.*;
import java.nio.file.Files;

/** Arguments: folders with real copies of the game, "us=path" or "ru=path". */
public class EditionTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    static void exe(File dir, int media) throws IOException {
        dir.mkdirs();
        try (DataOutputStream out = new DataOutputStream(new FileOutputStream(new File(dir, "default.xex")))) {
            out.writeInt(0x58455832);
            for (int i = 0; i < 4; ++i) out.writeInt(0);
            out.writeInt(2);
            out.writeInt(0x10100); out.writeInt(1);
            out.writeInt(0x40006); out.writeInt(40);
            out.writeInt(media);
        }
    }

    static void update(File file, int media) throws IOException {
        file.getParentFile().mkdirs();
        try (RandomAccessFile out = new RandomAccessFile(file, "rw")) {
            out.write("LIVE".getBytes("US-ASCII"));
            out.seek(0x344); out.writeInt(0x000B0000);
            out.seek(0x354); out.writeInt(media);
            out.seek(0x360); out.writeInt(0x45410822);
        }
    }

    public static void main(String[] args) throws Exception {
        File base = Files.createTempDirectory("edition").toFile();
        File storage = new File(base, "content"), pending = new File(base, "pending");
        String id = "1A802F164F2953F3407D2FBDFDB9C820575953CF45";
        check(DiscData.vehiclePack(id), "sport bundle");
        String booster = "86D69119F97848FF1FBC9C5654648B3630E798E445";
        check(!DiscData.vehiclePack(booster), "track update");
        File tracks = new File(storage, "00000002/" + booster + "/spa.bin");
        File car = new File(storage, "00000002/" + id + "/car.bin");
        File header = new File(storage, "Headers/00000002/" + id + ".header");
        File queued = new File(pending, id);
        File save = new File(storage, "00000001/save");
        for (File f : new File[]{car, header, queued, save, tracks}) {
            Files.createDirectories(f.getParentFile().toPath());
            Files.write(f.toPath(), new byte[]{42});
        }
        for (boolean on : new boolean[]{false, false, true, true}) {
            DiscData.switchDlc(storage, pending, on);
            for (File f : new File[]{car, header, queued}) {
                check(f.exists() == on, f.getPath());
                if (on) check(Files.readAllBytes(f.toPath())[0] == 42, "DLC contents");
            }
            check(Files.readAllBytes(tracks.toPath())[0] == 42, "tracks");
            check(Files.readAllBytes(save.toPath())[0] == 42, "save");
        }
        File us = new File(base, "alternativeGame");
        check(Edition.find(us) == null, "nothing there");
        exe(us, 0x23801945);
        check(Edition.find(us).problem() != null, "update is required");
        update(new File(us, "45410822/000B0000/other"), 0x711A72AA);
        check(Edition.find(us).update == null, "update of another version");
        update(new File(us, "45410822/000B0000/tu0000000B_00000000"), 0x23801945);
        new File(us, "45410822/00000002").mkdirs();
        new File(us, "NFS").mkdirs();
        for (File pick : new File[]{us, new File(us, "NFS")}) {
            Edition.Source s = Edition.find(pick);
            check(s.edition == Edition.US && s.problem() == null && s.disc.equals(us)
                    && s.addons.equals(new File(us, "45410822/00000002")), "pick " + pick);
        }

        File ru = new File(base, "app/ProStreet/game");
        exe(new File(ru, "NFSPS"), 0x711A72AA);
        update(new File(ru, "NFSProStreetRussianTU2/Cache/" + Edition.TU), 0x711A72AA);
        for (File pick : new File[]{ru, new File(ru, "NFSPS"), ru.getParentFile(), new File(base, "app")}) {
            Edition.Source s = Edition.find(pick);
            check(s != null && s.edition == Edition.RU && s.problem() == null, "pick " + pick);
        }
        File odd = new File(base, "odd");
        exe(odd, 0x12345678);
        check(Edition.find(odd).problem().contains("12345678"), "unknown version is named");

        check(Stfs.position(0) == 0xC000 && Stfs.position(0xAA) == 0xC000 + 0xAA000 + 0x2000L
                && Stfs.position(0x154) == 0xC000 + 0x154000 + 0x3000L, "hash tables are skipped");

        for (String arg : args) {
            Edition want = arg.startsWith("us=") ? Edition.US : Edition.RU;
            Edition.Source s = Edition.find(new File(arg.substring(3)));
            check(s != null && s.edition == want && s.problem() == null, arg);
            File dest = new File(base, "disc-" + want), user = new File(base, "user-" + want);
            File shaders = new File(want == Edition.US ? "private/23801945/shaders/us-compact.nfsp"
                    : "private/711A72AA/shaders/ru-compact.nfsp");
            s.addons = null; // only links and small files here
            try (InputStream in = new FileInputStream(shaders)) {
                DiscData.prepare(s, dest, user, in, true, message -> {});
            }
            for (int i = 0; i < want.names.length; ++i) {
                File f = new File(dest, want.names[i]);
                check(f.isFile() && (want.names[i].endsWith(".xex") || f.length() == want.sizes[i]), f.getPath());
            }
            check(GameData.digest(new File(dest, "game/default.xexp")).equals(want.patchHash), "patch");
            System.out.println("real copy OK: " + want + ", " + want.names.length + " files");
        }
        System.out.println("PASS");
    }
}
