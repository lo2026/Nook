package local.tab4.themes;

import java.io.File;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/** Enumerates shared storage directly, independent of MediaStore and MIME mappings. */
final class BookFiles {
    private static final int SEARCH_LIMIT = 2000;
    final ArrayList<File> items = new ArrayList<>();
    boolean incomplete;
    boolean truncated;

    static boolean supported(String name) {
        if (name == null || name.lastIndexOf('.') <= 0) return false;
        String ext = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.US);
        return ext.equals("pdf") || ext.equals("epub") || ext.equals("cbz") || ext.equals("cbr");
    }

    static BookFiles list(File start, boolean recursive) throws IOException, InterruptedException {
        BookFiles result = new BookFiles();
        ArrayList<File> folders = new ArrayList<>();
        ArrayDeque<File> pending = new ArrayDeque<>();
        Set<String> visited = new HashSet<>();
        File root = start.getCanonicalFile();
        String prefix = root.getPath() + File.separator;
        pending.add(root);
        while (!pending.isEmpty() && !result.truncated) {
            if (Thread.interrupted()) throw new InterruptedException();
            File directory = pending.removeFirst();
            if (!visited.add(directory.getPath())) continue;
            File[] children = directory.listFiles();
            if (children == null) {
                if (directory.equals(root)) throw new IOException("Cannot list folder");
                result.incomplete = true;
                continue;
            }
            for (File file : children) {
                if (Thread.interrupted()) throw new InterruptedException();
                try {
                    File canonical = file.getCanonicalFile();
                    if (!canonical.getPath().startsWith(prefix) || !canonical.equals(file)) continue;
                    if (file.isDirectory()) {
                        if (recursive) pending.addLast(file);
                        else folders.add(file);
                    } else if (supported(file.getName()) && file.isFile()) {
                        if (recursive && result.items.size() == SEARCH_LIMIT) {
                            result.truncated = true;
                            break;
                        }
                        result.items.add(file);
                    }
                } catch (IOException | SecurityException e) {
                    result.incomplete = true;
                }
            }
        }
        Collections.sort(folders, (a,b) -> Books.compare(a.getName(),b.getName()));
        Collections.sort(result.items, (a,b) -> Books.compare(a.getName(),b.getName()));
        result.items.addAll(0,folders);
        return result;
    }
}
