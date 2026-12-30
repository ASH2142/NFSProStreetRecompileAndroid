package dev.ash.ruboot;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/**
 * Vulkan drivers imported from adrenotools packages: a zip with meta.json and .so files.
 * Follows Drivers.java of NFSMW-Recompiled-Mobile 248aff9 (GPL-3.0).
 */
final class Drivers {
    private static final long LIMIT = 256L << 20;
    private static final String ENTRY = ".library";

    /** Imported driver name -> path of its library. */
    static Map<String, String> list(File root) {
        Map<String, String> out = new TreeMap<>();
        File[] folders = root.listFiles(File::isDirectory);
        if (folders != null) for (File folder : folders) {
            try {
                String name = new String(Files.readAllBytes(new File(folder, ENTRY).toPath()), "UTF-8");
                File lib = new File(folder, name);
                if (lib.isFile()) out.put(folder.getName(), lib.getAbsolutePath());
            } catch (IOException ignored) {}  // unfinished import
        }
        return out;
    }

    /** The driver was built against Linux libraries that Android does not have. */
    static final class Incomplete extends IOException {
        Incomplete(String library) { super(library); }
    }

    private static void complete(File folder, String library) throws IOException {
        String bytes = new String(Files.readAllBytes(new File(folder, library).toPath()), "ISO-8859-1");
        for (String need : new String[] {"libz.so.1", "libzstd.so.1"})
            if (bytes.contains("\0" + need + "\0") && !new File(folder, need).isFile()) throw new Incomplete(need);
    }

    private static String field(String json, String key) {
        Matcher m = Pattern.compile("\"" + key + "\"\\s*:\\s*\"([^\"\\\\]*)\"").matcher(json);
        return m.find() ? m.group(1) : null;
    }

    static String add(File root, InputStream zip) throws IOException {
        File tmp = new File(root, ".import");
        remove(tmp);
        Files.createDirectories(tmp.toPath());
        try {
            String title = null, library = null, first = null;
            long total = 0;
            try (ZipInputStream in = new ZipInputStream(zip)) {
                byte[] buffer = new byte[65536];
                for (ZipEntry e; (e = in.getNextEntry()) != null;) {
                    // Flat names only, so an entry cannot escape the folder.
                    String name = new File(e.getName()).getName();
                    boolean meta = name.equals("meta.json");
                    if (e.isDirectory() || name.startsWith(".") || !(meta || name.endsWith(".so"))) continue;
                    ByteArrayOutputStream text = new ByteArrayOutputStream();
                    try (OutputStream out = meta ? text : new FileOutputStream(new File(tmp, name))) {
                        for (int n; (n = in.read(buffer)) > 0;) {
                            if ((total += n) > LIMIT) throw new IOException("zip > 256 MB");
                            out.write(buffer, 0, n);
                        }
                    }
                    if (meta) {
                        title = field(text.toString("UTF-8"), "name");
                        library = field(text.toString("UTF-8"), "libraryName");
                    } else if (first == null) first = name;
                }
            }
            if (library == null) library = first;
            if (library == null || !new File(library).getName().equals(library)
                    || !new File(tmp, library).isFile()) throw new IOException("no .so");
            complete(tmp, library);
            String name = (title == null ? library.replace(".so", "") : title)
                    .replaceAll("[^A-Za-z0-9._-]+", "_").replaceAll("^\\.+|_+$", "");
            if (name.isEmpty()) name = "driver";
            Files.write(new File(tmp, ENTRY).toPath(), library.getBytes("UTF-8"));
            File[] files = tmp.listFiles();
            if (files != null) for (File f : files) f.setReadOnly();  // required to load it
            File target = new File(root, name);
            remove(target);
            if (!tmp.renameTo(target)) throw new IOException("rename");
            return name;
        } finally {
            remove(tmp);
        }
    }

    static void remove(File folder) {
        File[] files = folder.listFiles();
        if (files != null) for (File f : files) f.delete();
        folder.delete();
    }
}
