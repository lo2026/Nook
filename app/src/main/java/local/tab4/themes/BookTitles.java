package local.tab4.themes;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;
import com.shockwave.pdfium.PdfDocument;
import com.shockwave.pdfium.PdfiumCore;
import java.io.File;
import java.io.IOException;

final class BookTitles {
    static final String META = ".title1";
    static final String CUSTOM = ".custom";

    static String display(SharedPreferences prefs, String id) {
        return choose(prefs.getString(id,""), prefs.getString(id+META,""), prefs.getString(id+CUSTOM,""));
    }

    static String choose(String filename, String embedded, String custom) {
        if (!custom.isEmpty()) return custom;
        return embedded.isEmpty() ? filename : embedded;
    }

    static String clean(String value) {
        if (value == null || value.length() > 2048) return "";
        String title = value.replaceAll("[\\p{Z}\\p{Cc}\\uFEFF]+"," ").trim();
        if (title.length()>300 || title.equalsIgnoreCase("untitled") || title.equalsIgnoreCase("unknown")
                || title.equalsIgnoreCase("untitled document")) return "";
        return title;
    }

    // Empty is also a cached result. Files in the library are immutable private copies.
    static String read(Context context, String id) {
        File file = context.getFileStreamPath(id);
        try {
            return clean(id.endsWith(".pdf") ? pdf(context,file) : Books.embeddedTitle(file));
        } catch (Exception | LinkageError ignored) {
            // Missing, malformed or unsupported metadata must not prevent a book from opening.
            return "";
        }
    }

    private static String pdf(Context context, File file) throws IOException {
        PdfiumCore core = new PdfiumCore(context);
        ParcelFileDescriptor fd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
        PdfDocument doc = null;
        try {
            doc = core.newDocument(fd);
            return core.getDocumentMeta(doc).getTitle();
        } finally {
            if (doc != null) core.closeDocument(doc);
            else fd.close();
        }
    }
}
