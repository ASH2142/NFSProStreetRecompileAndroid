package dev.ash.ruboot;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.Map;

/** Launcher choices and how they reach the game. Pure Java, no Android types. */
final class Settings {
    static final int[] SCENE = {50, 75, 100, 150};       // percent of 1280x720
    static final int[] OUTPUT = {0, 1080, 720};          // screen lines, 0 = native
    static final String[] UPSCALE = {"bilinear", "gsr", "fsr", "cas"};
    static final String AUTO = "auto", SYSTEM = "system", TURNIP = "turnip";

    /** Turnip only drives Adreno (KGSL), and the bundled build cannot start on SM8750. */
    static String driver(String choice, String soc, boolean kgsl) {
        if (!AUTO.equals(choice)) return choice;
        return kgsl && !"SM8750".equals(soc) ? TURNIP : SYSTEM;
    }

    /** Lines read by the native side from files/launcher.cfg. */
    static String config(int scene, String upscale, String driver, boolean weak) {
        Map<String, String> out = new LinkedHashMap<>();
        out.put("driver", driver);
        out.put("ru_resolution", Integer.toString(scene));
        out.put("present_effect", upscale);
        out.put("ru_weak", weak ? "7" : "0");
        StringBuilder text = new StringBuilder();
        for (Map.Entry<String, String> e : out.entrySet())
            text.append(e.getKey()).append('=').append(e.getValue()).append('\n');
        return text.toString();
    }

    /** Fixed surface size with the screen's shape, or null for the native one. */
    static int[] output(int lines, int width, int height) {
        int w = Math.max(width, height), h = Math.min(width, height);
        if (lines <= 0 || lines >= h || h <= 0) return null;
        return new int[]{(w * lines / h + 1) & ~1, lines};
    }

    /** Path of a folder chosen in the system picker, or null if it has none. */
    static File fromTree(String documentId, File primary) {
        int colon = documentId.indexOf(':');
        if (colon <= 0) return null;
        String volume = documentId.substring(0, colon), rest = documentId.substring(colon + 1);
        if (volume.equals("raw")) return rest.startsWith("/") ? new File(rest) : null;
        File root = volume.equals("primary") ? primary
                : volume.equals("home") ? new File(primary, "Documents")
                : volume.matches("[0-9A-Fa-f]{4}-[0-9A-Fa-f]{4}|[0-9A-Fa-f]{16}|[0-9A-Fa-f-]{36}")
                        ? new File("/storage", volume) : null;
        return root == null ? null : rest.isEmpty() ? root : new File(root, rest);
    }
}
