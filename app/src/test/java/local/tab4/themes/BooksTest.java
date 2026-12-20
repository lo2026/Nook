package local.tab4.themes;

import java.io.*;
import java.nio.file.Files;
import java.util.zip.*;
import org.junit.*;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class BooksTest {
    @Rule public TemporaryFolder folder = new TemporaryFolder();

    private File zip(String file, String... entries) throws Exception {
        File result=folder.newFile(file);
        try (ZipOutputStream out=new ZipOutputStream(new FileOutputStream(result))) {
            for (int i=0; i<entries.length; i+=2) {
                out.putNextEntry(new ZipEntry(entries[i]));
                out.write(entries[i+1].getBytes("UTF-8"));
                out.closeEntry();
            }
        }
        return result;
    }

    @Test public void epubSpineAndRelativePaths() throws Exception {
        File file=zip("test.epub",
            "META-INF/container.xml","<container><rootfile full-path='OPS/book.opf'/></container>",
            "OPS/book.opf","<package xmlns='http://www.idpf.org/2007/opf'><manifest>"
                +"<item id='a' href='first.html'/><item id='b' href='../Text/a%20b.html#mark'/>"
                +"</manifest><spine><itemref idref='b'/><itemref idref='a'/></spine></package>",
            "OPS/first.html","<body>Second</body>",
            "Text/a b.html","<head>Hidden</head><body>First<script>discard</script></body>");
        try (Books book=Books.open(file)) {
            assertEquals(2,book.size());
            assertEquals("First</body>",book.chapter(0));
            assertEquals("Second</body>",book.chapter(1));
        }
    }

    @Test public void comicOrderAndExtraction() throws Exception {
        File file=zip("test.cbz","10.png","ten","2.PNG","two","ComicInfo.xml","metadata","__MACOSX/._2.png","skip");
        File tmp=folder.newFile();
        try (Books book=Books.open(file)) {
            assertEquals(2,book.size());
            book.image(0,tmp);
            assertEquals("two",new String(Files.readAllBytes(tmp.toPath()),"UTF-8"));
            book.image(1,tmp);
            assertEquals("ten",new String(Files.readAllBytes(tmp.toPath()),"UTF-8"));
        }
    }

    @Test public void storedRar4Entry() throws Exception {
        // Minimal generated RAR4 fixture with one stored entry named 1.png.
        String hex="526172211a0700cf907300000d000000000000000e487400802500090000000900000002a798b551000021501430050020000000312e706e67706167652064617461c43d7b00400700";
        File file=folder.newFile("test.cbr");
        try (OutputStream out=new FileOutputStream(file)) {
            for (int i=0;i<hex.length();i+=2) out.write(Integer.parseInt(hex.substring(i,i+2),16));
        }
        File tmp=folder.newFile();
        try (Books book=Books.open(file)) {
            assertEquals(1,book.size());
            book.image(0,tmp);
            assertEquals("page data",new String(Files.readAllBytes(tmp.toPath()),"UTF-8"));
        }
    }

    @Test(expected=IOException.class) public void boundedCopy() throws Exception {
        Books.copy(new ByteArrayInputStream(new byte[1024]),new ByteArrayOutputStream(),1023);
    }

    @Test(expected=IOException.class) public void rejectEntityDeclarations() throws Exception {
        Books.open(zip("bad.epub","META-INF/container.xml","<!DOCTYPE x [<!ENTITY test 'abc'>]><x/>"));
    }
}
