package local.tab4.themes;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import static org.junit.Assert.*;

public class BookFilesTest {
    @Rule public TemporaryFolder storage = new TemporaryFolder();

    @Test public void supportedNamesAreCaseInsensitive() {
        for (String name : new String[]{"Book.EPUB", "Résumé (2).Pdf", "A.B.cbZ", "01.CBR"})
            assertTrue(name, BookFiles.supported(name));
        for (String name : new String[]{null, "pdf", ".pdf", "title.pdf.part", "comic.rar", "a.epub.zip"})
            assertFalse(name, BookFiles.supported(name));
    }

    @Test public void folderViewShowsDirectoriesFirstAndDoesNotDescend() throws Exception {
        File downloads = storage.newFolder("Download");
        File later = storage.newFile("Vol 10.pdf");
        File first = storage.newFile("Vol 2.PDF");
        storage.newFile("vol.txt");
        storage.newFile("Download/book.epub");
        BookFiles result = BookFiles.list(storage.getRoot(), false);
        assertEquals(Arrays.asList(downloads, first, later), result.items);
    }

    @Test public void findBooksIgnoresMediaIndexAndFindsAllFourFormats() throws Exception {
        storage.newFolder("Download","Novels");
        storage.newFolder("Comics");
        storage.newFile("Download/.nomedia");
        File one = storage.newFile("Download/Novels/1.Epub");
        File two = storage.newFile("Download/2.PDF");
        File three = storage.newFile("Comics/3.cbz");
        File four = storage.newFile("Comics/4.cbr");
        storage.newFile("picture.png");
        BookFiles result = BookFiles.list(storage.getRoot(), true);
        assertEquals(Arrays.asList(one,two,three,four),result.items);
        assertFalse(result.incomplete);
        assertFalse(result.truncated);
    }

    @Test public void searchStaysWithinSelectedFolder() throws Exception {
        File books = storage.newFolder("Books");
        storage.newFile("other.pdf");
        File item = storage.newFile("Books/novel.epub");
        assertEquals(Collections.singletonList(item), BookFiles.list(books,true).items);
    }

    @Test(expected=IOException.class) public void removedCardIsReported() throws Exception {
        BookFiles.list(new File(storage.getRoot(),"unmounted"),true);
    }

    @Test public void searchIsBounded() throws Exception {
        for (int i=0; i<=2000; i++)
            Files.createFile(new File(storage.getRoot(),i+".pdf").toPath());
        BookFiles result=BookFiles.list(storage.getRoot(),true);
        assertEquals(2000,result.items.size());
        assertTrue(result.truncated);
    }
}
