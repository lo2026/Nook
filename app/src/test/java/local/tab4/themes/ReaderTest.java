package local.tab4.themes;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReaderTest {
    private final Navigation gestures = new Navigation();

    @Test public void tappingAnywhereIsOnlyATap() {
        for (int x : new int[]{1,400,799}) {
            gestures.start(x,400,10);
            assertEquals(Navigation.TAP,gestures.finish(x+1,401,800,false));
        }
    }

    @Test public void horizontalSwipeMustCoverAThirdOfScreen() {
        gestures.start(700,300,10);
        assertEquals(Navigation.NONE,gestures.finish(434,300,800,false));
        gestures.start(700,300,10);
        assertEquals(1,gestures.finish(433,300,800,false));
        gestures.start(0,300,10);
        assertEquals(-1,gestures.finish(500,375,1280,false));
        gestures.start(0,300,10);
        assertEquals(1,gestures.finish(500,375,1280,true));
    }

    @Test public void diagonalOrVerticalMovementCannotTurn() {
        gestures.start(700,300,10);
        assertEquals(Navigation.NONE,gestures.finish(300,600,800,false));
        gestures.start(700,300,10);
        assertFalse(gestures.move(699,340));
        assertEquals(Navigation.NONE,gestures.finish(50,301,800,false));
        gestures.start(700,300,10);
        gestures.move(100,310);
        assertEquals(Navigation.NONE,gestures.finish(700,300,800,false));
    }

    @Test public void originalChapterOffsetsSurviveReflow() {
        StringBuilder text=new StringBuilder();
        for (int i=0;i<800;i++) text.append("Paragraph ").append(i).append(".\n\n");
        Section section=new Section(text.toString());
        assertTrue(section.size()>5);
        for (int i=0;i<section.size();i++) {
            int start=section.start(i);
            assertEquals(i,section.rowAt(start));
            if (i>0) assertEquals(i-1,section.rowAt(start-1));
            assertTrue(text.toString().startsWith(section.passage(i),start));
        }
    }

    @Test public void longUnbrokenTextDoesNotSplitSurrogates() {
        StringBuilder text=new StringBuilder();
        for (int i=0;i<1399;i++) text.append('a');
        text.append("\uD83D\uDE03z");
        Section section=new Section(text.toString());
        assertEquals(1399,section.start(1));
        assertEquals(text.toString(),section.passage(0)+section.passage(1));
    }

    @Test public void adjacentTurnsReusePreparedDataAndEvictDistantPages() {
        ReadingWindow<ReadingWindow.Item> cache=new ReadingWindow<>(16);
        ReadingWindow.Item current=()->5, ahead=()->6;
        cache.display(8,current);
        cache.offer(9,ahead);
        cache.offer(7,()->6);
        assertSame(ahead,cache.get(9));
        cache.display(9,ahead);
        assertSame(current,cache.get(8));
        assertNull(cache.get(7));
        cache.offer(7,()->5);
        assertNull(cache.get(7));
        cache.display(8,current);
        assertEquals(7,cache.neighbor(true));
        assertSame(ahead,cache.get(9));
        cache.display(15,()->9);
        assertNull(cache.get(8));
        assertNull(cache.get(9));
    }

    @Test public void cachePrefersTravelDirectionAndRespectsByteLimit() {
        ReadingWindow<ReadingWindow.Item> cache=new ReadingWindow<>(8);
        cache.display(4,()->8);
        cache.offer(5,()->6);
        cache.offer(3,()->5);
        assertNotNull(cache.get(5));
        assertNull(cache.get(3));
        cache.offer(5,()->10);
        assertNull(cache.get(5));
        cache.clear();
        assertNull(cache.get(4));
    }
}
