package local.tab4.themes;

import com.github.junrar.Archive;
import com.github.junrar.rarfile.FileHeader;
import java.io.*;
import java.net.URLDecoder;
import java.util.*;
import java.util.zip.*;
import javax.xml.parsers.SAXParserFactory;
import org.xml.sax.*;
import org.xml.sax.helpers.DefaultHandler;

/** Archive work is confined to the reader's serial worker. No archive path is written to disk. */
final class Books implements Closeable {
    private static final int CHAPTER_LIMIT = 2 << 20, IMAGE_LIMIT = 24 << 20;
    private final List<String> entries = new ArrayList<>();
    private final Map<String, FileHeader> headers = new HashMap<>();
    private ZipFile zip;
    private Archive rar;

    static long copy(InputStream in, OutputStream out, long limit) throws IOException {
        byte[] buf = new byte[32768];
        long size = 0;
        int n;
        while ((n=in.read(buf)) != -1) {
            size += n;
            if (size > limit) throw new IOException("Size limit or available space exceeded.");
            out.write(buf,0,n);
        }
        return size;
    }

    static Books open(File file) throws Exception {
        Books book = new Books();
        try {
            if (file.getName().endsWith(".cbr")) {
                book.openRar(file);
                for (FileHeader h : book.rar.getFileHeaders()) {
                    String name = h.getFileName();
                    if (isImage(name)) {
                        book.headers.put(name,h);
                        book.entries.add(name);
                    }
                }
            } else {
                book.zip = new ZipFile(file);
                if (file.getName().endsWith(".epub")) book.spine();
                else {
                    Enumeration<? extends ZipEntry> all = book.zip.entries();
                    while (all.hasMoreElements()) {
                        String name = all.nextElement().getName();
                        if (isImage(name)) book.entries.add(name);
                    }
                }
            }
            if (book.entries.isEmpty()) throw new IOException("No readable sections or images.");
            if (!file.getName().endsWith(".epub")) Collections.sort(book.entries, Books::compare);
            return book;
        } catch (Exception e) {
            book.close();
            throw e;
        }
    }

    private void openRar(File file) throws Exception {
        rar = new Archive(file);
        if (rar.isPasswordProtected() || rar.getMainHeader().isSolid()
                || rar.getMainHeader().isMultiVolume())
            throw new IOException("Use a single, non-solid RAR4 comic without a password.");
    }

    private static boolean comicInfo(String path) {
        int slash = Math.max(path.lastIndexOf('/'),path.lastIndexOf((char)92));
        return path.substring(slash+1).equalsIgnoreCase("ComicInfo.xml");
    }

    // Scan only the metadata entries. No image decoding or page sorting for library rows.
    static String embeddedTitle(File file) throws Exception {
        try (Books book = new Books()) {
            if (file.getName().endsWith(".cbr")) {
                book.openRar(file);
                for (FileHeader header : book.rar.getFileHeaders()) {
                    if (!comicInfo(header.getFileName())) continue;
                    ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                    book.extract(header,buffer,CHAPTER_LIMIT);
                    return parseMetadata(buffer.toByteArray()).title;
                }
            } else {
                book.zip = new ZipFile(file);
                if (file.getName().endsWith(".epub")) {
                    String opf = book.metadata("META-INF/container.xml").root;
                    return opf == null ? null : book.metadata(opf).title;
                }
                Enumeration<? extends ZipEntry> entries = book.zip.entries();
                while (entries.hasMoreElements()) {
                    String path = entries.nextElement().getName();
                    if (comicInfo(path)) return book.metadata(path).title;
                }
            }
            return null;
        }
    }

    int size() { return entries.size(); }

    private static boolean isImage(String name) {
        return !name.startsWith("__MACOSX/") && !name.contains("/._")
                && name.toLowerCase(Locale.US).matches(".*\\.(png|jpe?g|webp|gif)");
    }

    // Numeric runs sort by significant length and value, without integer overflow.
    static int compare(String a, String b) {
        int i=0, j=0;
        while (i<a.length() && j<b.length()) {
            char x=Character.toLowerCase(a.charAt(i)), y=Character.toLowerCase(b.charAt(j));
            if (Character.isDigit(x) && Character.isDigit(y)) {
                int start=i, other=j;
                while (i<a.length() && Character.isDigit(a.charAt(i))) i++;
                while (j<b.length() && Character.isDigit(b.charAt(j))) j++;
                while (start<i-1 && a.charAt(start)=='0') start++;
                while (other<j-1 && b.charAt(other)=='0') other++;
                int d = (i-start)-(j-other);
                if (d==0) d=a.substring(start,i).compareTo(b.substring(other,j));
                if (d!=0) return d;
            } else {
                if (x!=y) return x-y;
                i++; j++;
            }
        }
        return i==a.length() && j==b.length() ? a.compareTo(b) : (a.length()-i)-(b.length()-j);
    }

    private byte[] read(String name) throws IOException {
        ZipEntry entry = zip.getEntry(name);
        if (entry == null) throw new IOException("Missing EPUB entry.");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream in=zip.getInputStream(entry)) { copy(in,out,CHAPTER_LIMIT); }
        return out.toByteArray();
    }

    private static class Metadata extends DefaultHandler {
        String root, title;
        private boolean inMetadata;
        private StringBuilder candidate;
        @Override public void characters(char[] text,int start,int length) {
            if (candidate!=null && candidate.length()<=2048)
                candidate.append(text,start,Math.min(length,2049-candidate.length()));
        }
        @Override public void endElement(String uri,String tag,String q) {
            if (candidate!=null && tag.equalsIgnoreCase("title")) {
                String name = BookTitles.clean(candidate.toString());
                if (!name.isEmpty()) title = name;
                candidate = null;
            }
            if ("metadata".equals(tag) || "ComicInfo".equalsIgnoreCase(tag)) inMetadata=false;
        }

        final Map<String,String> manifest = new HashMap<>();
        final List<String> order = new ArrayList<>();
        @Override public InputSource resolveEntity(String id, String url) throws SAXException {
            throw new SAXException("External entities disabled");
        }
        @Override public void startElement(String uri,String tag,String q,Attributes attrs) {
            if ("metadata".equals(tag) || "ComicInfo".equalsIgnoreCase(tag)) inMetadata=true;
            if (inMetadata && title==null && tag.equalsIgnoreCase("title")) candidate=new StringBuilder();
            if ("rootfile".equals(tag) && root==null) root=attrs.getValue("full-path");
            if ("item".equals(tag)) manifest.put(attrs.getValue("id"),attrs.getValue("href"));
            if ("itemref".equals(tag)) order.add(attrs.getValue("idref"));
        }
    }

    private Metadata metadata(String path) throws Exception {
        return parseMetadata(read(path));
    }

    private static Metadata parseMetadata(byte[] bytes) throws Exception {
        String xml = new String(bytes,"UTF-8");
        if (xml.contains("<!ENTITY") || xml.indexOf(0)>=0) throw new IOException("Unsupported EPUB metadata.");
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        Metadata result = new Metadata();
        factory.newSAXParser().parse(new InputSource(new StringReader(xml.replace("\uFEFF",""))),result);
        return result;
    }

    private void spine() throws Exception {
        String opf = metadata("META-INF/container.xml").root;
        if (opf == null) throw new IOException("Missing EPUB package.");
        Metadata data = metadata(opf);
        for (String id : data.order) {
            String href = data.manifest.get(id);
            if (href == null) continue;
            String relative = URLDecoder.decode(href.split("[#?]",2)[0].replace("+","%2B"),"UTF-8");
            String path = opf.substring(0,opf.lastIndexOf('/')+1) + relative;
            List<String> parts = new ArrayList<>();
            for (String part : path.split("/")) {
                if (part.equals("..")) {
                    if (parts.isEmpty()) throw new IOException("Invalid EPUB path.");
                    parts.remove(parts.size()-1);
                } else if (!part.isEmpty() && !part.equals(".")) parts.add(part);
            }
            StringBuilder key = new StringBuilder();
            for (String part : parts) {
                if (key.length()>0) key.append('/');
                key.append(part);
            }
            entries.add(key.toString());
        }
    }

    String chapter(int index) throws IOException {
        String html = new String(read(entries.get(index)),"UTF-8");
        return html.replaceFirst("(?is)^.*?<body\\b[^>]*>","")
                .replaceAll("(?is)<(style|script)\\b[^>]*>.*?</\\1\\s*>","")
                .replaceAll("(?is)<img\\b[^>]*>"," [Image] ");
    }

    void image(int index, File cache) throws Exception {
        String name = entries.get(index);
        try (FileOutputStream out = new FileOutputStream(cache)) {
            if (rar == null) {
                try (InputStream in=zip.getInputStream(zip.getEntry(name))) { copy(in,out,IMAGE_LIMIT); }
            } else {
                extract(headers.get(name),out,IMAGE_LIMIT);
            }
        }
    }

    private void extract(FileHeader header,OutputStream out,int limit) throws Exception {
        if (header.getFullUnpackSize()>limit) throw new IOException("Archive entry too large.");
        rar.extractFile(header,new OutputStream() {
            int remaining=limit;
            @Override public void write(int b) throws IOException {
                if (--remaining<0) throw new IOException("Archive entry too large.");
                out.write(b);
            }
            @Override public void write(byte[] bytes,int off,int len) throws IOException {
                if ((remaining-=len)<0) throw new IOException("Archive entry too large.");
                out.write(bytes,off,len);
            }
        });
    }

    @Override public void close() throws IOException {
        if (zip!=null) zip.close();
        if (rar!=null) rar.close();
    }
}
