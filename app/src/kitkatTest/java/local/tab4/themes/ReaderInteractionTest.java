package local.tab4.themes;
import org.junit.*;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;
import org.robolectric.*;
import org.robolectric.annotation.*;
import android.graphics.Bitmap;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.zip.*;
import java.util.concurrent.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=19,application=Application.class,qualifiers="w800dp-h1280dp-mdpi")
public class ReaderInteractionTest {
    ReaderActivity a;
    void entry(ZipOutputStream z,String name,String value) throws Exception {
        z.putNextEntry(new ZipEntry(name));
        z.write(value.getBytes("UTF-8")); z.closeEntry();
    }
    void waitForPage() throws Exception {
        for(int i=0;i<5;i++) {
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(80,TimeUnit.MILLISECONDS);
            LibraryActivity.IO.submit(()->{}).get(10,TimeUnit.SECONDS);
        }
    }
    void action(int type,float x,float y) {
        MotionEvent e=MotionEvent.obtain(30,50,type,x,y,0);
        a.dispatchTouchEvent(e); e.recycle();
    }
    void swipe(float x,float y) throws Exception {
        action(MotionEvent.ACTION_DOWN,x,150);action(MotionEvent.ACTION_MOVE,(x+y)/2,152);action(MotionEvent.ACTION_UP,y,153);waitForPage();
    }
    void check(int index) {
        TextView status=a.findViewById(R.id.status);
        assertTrue(status.getText().toString(), status.getText().toString().startsWith("Section "+index+" of 19"));
        ListView list=a.findViewById(R.id.prose);
        assertTrue(list.getCount()>2);
        assertEquals(0,list.getFirstVisiblePosition());
        assertTrue(((TextView)list.getChildAt(0)).getText().toString().startsWith("Section"+index));
    }
    @Test public void navigateNineteenSectionsWithAndWithoutWorker() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        try(ZipOutputStream z=new ZipOutputStream(app.openFileOutput("test.epub",0))){
            entry(z,"META-INF/container.xml","<container><rootfile full-path='book.opf'/></container>");
            String items="",spine="";
            for(int i=1;i<=19;i++){
                String text="Section"+i;
                for(int j=0;j<90;j++) text+="<p>Some sample text in this paragraph to make this longer.</p>";
                entry(z,i+".html","<body>"+text+"</body>");
                items+="<item id='i"+i+"' href='"+i+".html'/>";
                spine+="<itemref idref='i"+i+"'/>";
            }
            entry(z,"book.opf","<package><manifest>"+items+"</manifest><spine>"+spine+"</spine></package>");
        }
        a=Robolectric.buildActivity(ReaderActivity.class,new Intent(app,ReaderActivity.class).putExtra("id","test.epub")).setup().get();
        waitForPage();check(1);
        swipe(760,760);check(1);assertEquals(View.GONE,a.findViewById(R.id.bar).getVisibility());
        swipe(40,40);check(1);assertEquals(View.VISIBLE,a.findViewById(R.id.bar).getVisibility());
        swipe(730,615);check(1);
        // A prepared turn must complete even when the document worker cannot run.
        CountDownLatch busy=new CountDownLatch(1), release=new CountDownLatch(1);
        LibraryActivity.IO.execute(() -> {
            busy.countDown();
            try {release.await(10,TimeUnit.SECONDS);} catch(InterruptedException e){throw new RuntimeException(e);}
        });
        assertTrue(busy.await(5,TimeUnit.SECONDS));
        try {
            action(MotionEvent.ACTION_DOWN,730,150);action(MotionEvent.ACTION_MOVE,410,152);action(MotionEvent.ACTION_UP,120,153);
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(100,TimeUnit.MILLISECONDS);
            check(2);
        } finally { release.countDown(); }
        waitForPage();
        ListView list=a.findViewById(R.id.prose);
        list.setSelectionFromTop(2,0); waitForPage();
        assertEquals(2,list.pointToPosition(100,list.getPaddingTop()+2));
        action(MotionEvent.ACTION_DOWN,365,400); action(MotionEvent.ACTION_MOVE,340,310); action(MotionEvent.ACTION_UP,330,120); waitForPage();
        assertTrue(((TextView)a.findViewById(R.id.status)).getText().toString().startsWith("Section 2 of"));
        a.findViewById(R.id.next).performClick();waitForPage();check(3);
        a.findViewById(R.id.previous).performClick();waitForPage();check(2);
        swipe(120,720);check(1);
    }

    @Test public void comicPagesUseTheSameGestureRules() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        try (ZipOutputStream z=new ZipOutputStream(app.openFileOutput("comic.cbz",0))) {
            for (int i=1;i<=3;i++) {
                z.putNextEntry(new ZipEntry("Page"+i+".png"));
                Bitmap image=Bitmap.createBitmap(32,48,Bitmap.Config.ARGB_8888);
                image.eraseColor(0xff000000 | (i*60));
                assertTrue(image.compress(Bitmap.CompressFormat.PNG,100,z));
                z.closeEntry();
            }
        }
        a=Robolectric.buildActivity(ReaderActivity.class,new Intent(app,ReaderActivity.class)
                .putExtra("id","comic.cbz")).setup().get();
        waitForPage();
        TextView status=a.findViewById(R.id.status);
        assertTrue(status.getText().toString(),status.getText().toString().startsWith("Page 1 of 3"));
        swipe(730,730);
        assertTrue(status.getText().toString().startsWith("Page 1 of 3"));
        swipe(690,100);
        assertTrue(status.getText().toString().startsWith("Page 2 of 3"));
        a.onLowMemory();
        waitForPage();
        swipe(100,690);
        assertTrue(status.getText().toString().startsWith("Page 1 of 3"));
    }

    private AlertDialog renameDialog(ListView list) throws Exception {
        list.getOnItemLongClickListener().onItemLongClick(list,list.getChildAt(0),0,0);
        waitForPage();
        AlertDialog menu=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        ListView options=menu.getListView();
        options.performItemClick(options.getChildAt(1),1,1);
        waitForPage();
        return org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
    }

    @Test public void upgradeRenameAndResetKeepFilenameAndProgress() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        String id="old.epub", filename="download_0042.epub";
        try(ZipOutputStream zip=new ZipOutputStream(app.openFileOutput(id,0))) {
            entry(zip,"META-INF/container.xml","<container><rootfile full-path='book.opf'/></container>");
            entry(zip,"book.opf","<package><metadata><title>Winter Sun</title></metadata></package>");
        }
        SharedPreferences shelf=app.getSharedPreferences("shelf",0);
        shelf.edit().putStringSet("books",java.util.Collections.singleton(id))
                .putString(id,filename).putInt(id+".index",4).putInt(id+".count",10)
                .putStringSet(id+".marks",java.util.Collections.singleton("00000004:00000080")).commit();
        LibraryActivity library=Robolectric.buildActivity(LibraryActivity.class).setup().get();
        waitForPage();
        ListView list=library.findViewById(R.id.books);
        assertEquals("Winter Sun",((TextView)list.getChildAt(0).findViewById(android.R.id.text1)).getText().toString());
        assertEquals(filename,((TextView)list.getChildAt(0).findViewById(R.id.filename)).getText().toString());
        AlertDialog editor=renameDialog(list);
        EditText field=(EditText)Shadows.shadowOf(editor).getView();
        field.setText("Liam's copy");
        editor.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForPage();
        assertEquals("Liam's copy",BookTitles.display(shelf,id));
        assertEquals(filename,shelf.getString(id,""));
        renameDialog(list).getButton(DialogInterface.BUTTON_NEUTRAL).performClick();
        waitForPage();
        assertEquals("Winter Sun",BookTitles.display(shelf,id));
        assertEquals(4,shelf.getInt(id+".index",0));
        assertTrue(shelf.getStringSet(id+".marks",null).contains("00000004:00000080"));
    }

    private boolean keepsScreenOn(Activity activity) {
        return (activity.getWindow().getAttributes().flags &
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) != 0;
    }

    @Test public void darkUpgradeOffersLightAndOnlyInternalBrowser() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        SharedPreferences prefs=app.getSharedPreferences("shelf",0);
        prefs.edit().putBoolean("dark",true).commit();
        for (boolean dark : new boolean[]{true,false}) {
            LibraryActivity library=Robolectric.buildActivity(LibraryActivity.class).setup().get();
            assertFalse(keepsScreenOn(library));
            assertEquals("Nook",library.getString(R.string.app_name));
            Menu menu=new PopupMenu(library,library.findViewById(R.id.add)).getMenu();
            library.onCreateOptionsMenu(menu);
            assertEquals(3,menu.size());
            assertEquals(dark ? "Light theme" : "Dark theme",menu.getItem(0).getTitle());
            assertEquals("Help",menu.getItem(1).getTitle());
            assertEquals("About",menu.getItem(2).getTitle());
            library.findViewById(R.id.add).performClick();
            Intent launch=Shadows.shadowOf(library).getNextStartedActivity();
            assertEquals(BrowserActivity.class.getName(),launch.getComponent().getClassName());
            assertTrue(menu.performIdentifierAction(menu.getItem(0).getItemId(),0));
            assertEquals(!dark,prefs.getBoolean("dark",dark));
        }
    }

    private void changeIcons(boolean checked) throws Exception {
        a.findViewById(R.id.optionsButton).performClick();
        waitForPage();
        AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
        CheckBox option=dialog.findViewById(R.id.iconControls);
        assertEquals(!checked,option.isChecked());
        option.performClick();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).performClick();
        waitForPage();
    }

    @Test public void readerKeepAwakeAndIconTrial() throws Exception {
        Application app=RuntimeEnvironment.getApplication();
        try (ZipOutputStream z=new ZipOutputStream(app.openFileOutput("trial.epub",0))) {
            entry(z,"META-INF/container.xml","<container><rootfile full-path='book.opf'/></container>");
            entry(z,"book.opf","<package><manifest><item id='a' href='one.xhtml'/><item id='b' href='two.xhtml'/>"
                    +"</manifest><spine><itemref idref='a'/><itemref idref='b'/></spine></package>");
            entry(z,"one.xhtml","<body>First</body>");
            entry(z,"two.xhtml","<body>Second</body>");
        }
        org.robolectric.android.controller.ActivityController<ReaderActivity> controller =
                Robolectric.buildActivity(ReaderActivity.class,new Intent(app,ReaderActivity.class)
                        .putExtra("id","trial.epub")).setup();
        a=controller.get();
        waitForPage();
        assertTrue(keepsScreenOn(a));
        assertTrue(a.findViewById(R.id.next) instanceof Button);
        changeIcons(true);
        ViewGroup actions=a.findViewById(R.id.readerActions);
        String[] labels={"Previous","Go to","Bookmarks","Display","Next"};
        assertEquals(5,actions.getChildCount());
        for(int i=0;i<5;i++) {
            ImageButton button=(ImageButton)actions.getChildAt(i);
            assertNotNull(button.getDrawable());
            assertEquals(labels[i],button.getContentDescription());
            assertTrue(button.performLongClick());
        }
        a.findViewById(R.id.next).performClick();
        waitForPage();
        TextView status=a.findViewById(R.id.status);
        assertTrue(status.getText().toString().startsWith("Section 2 of 2"));
        changeIcons(false);
        assertTrue(a.findViewById(R.id.next) instanceof Button);
        assertTrue(status.getText().toString().startsWith("Section 2 of 2"));
        controller.pause();
        assertFalse(keepsScreenOn(a));
        controller.resume();
        assertTrue(keepsScreenOn(a));
        controller.pause().stop().destroy();
    }
}
