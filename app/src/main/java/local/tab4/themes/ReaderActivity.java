package local.tab4.themes;

import android.app.*;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;

public final class ReaderActivity extends Activity {
    private SharedPreferences prefs;
    private String id;
    private Pages pages;
    private ScrollView scroll;
    private ListView prose;
    private Passages passages;
    private TextView status;
    private View surface, readingPane;
    private int ink;
    private ImageView image;
    private View bar, page;
    private final Navigation navigation=new Navigation();
    private boolean tracking,intercepted;
    private volatile boolean active;
    private volatile int generation;
    private volatile int memoryEpoch;
    private final ReadingWindow<Pages.Page> window=new ReadingWindow<>(
            Math.min(16L<<20,Runtime.getRuntime().maxMemory()/6));
    private int index, count;
    private boolean ready, loading, wide, reversed;
    private volatile boolean disposed;

    @Override protected void onCreate(Bundle saved) {
        prefs=getSharedPreferences("shelf",MODE_PRIVATE);
        int paper=prefs.getInt("paper",1);
        if (paper==2 || prefs.getBoolean("dark",false)) setTheme(android.R.style.Theme_DeviceDefault_NoActionBar);
        super.onCreate(saved);
        id=getIntent().getStringExtra("id");
        pages=new Pages(this,id);
        setContentView(R.layout.reader);
        scroll=findViewById(R.id.scroll);
        page=findViewById(R.id.page);
        prose=findViewById(R.id.prose);
        image=findViewById(R.id.picture);
        status=findViewById(R.id.status);
        surface=pages.epub ? prose : scroll;
        readingPane=findViewById(R.id.readingPane);
        readingPane.setContentDescription("Toggle reading controls");
        bar=findViewById(R.id.bar);
        wide=prefs.getBoolean("wide",false);
        reversed=prefs.getBoolean("rtl",false);
        int white=paper==1 ? 0xfff6efd9 : Color.WHITE;
        ink=paper==2 ? 0xffdddddd : Color.BLACK;
        surface.setBackgroundColor(paper==2 ? 0xff151515 : white);
        // The opaque reading surface already fills this window.
        getWindow().setBackgroundDrawable(null);
        scroll.setVisibility(pages.epub ? View.GONE : View.VISIBLE);
        prose.setVisibility(pages.epub ? View.VISIBLE : View.GONE);
        image.setVisibility(pages.epub ? View.GONE : View.VISIBLE);
        ColorMatrix matrix=new ColorMatrix();
        if (prefs.getBoolean("gray",true)) matrix.setSaturation(0);
        if (paper==1) matrix.postConcat(new ColorMatrix(new float[]{
                .965f,0,0,0,0, 0,.937f,0,0,0, 0,0,.851f,0,0, 0,0,0,1,0}));
        if (paper==2 && id.endsWith(".pdf")) matrix.postConcat(new ColorMatrix(new float[]{
                -.8f,0,0,0,225, 0,-.8f,0,0,225, 0,0,-.8f,0,225, 0,0,0,1,0}));
        image.setColorFilter(new ColorMatrixColorFilter(matrix));
        WindowManager.LayoutParams params=getWindow().getAttributes();
        int light=prefs.getInt("light",0);
        params.screenBrightness=light==0 ? -1f : Math.max(.04f,light/100f);
        getWindow().setAttributes(params);
        bindActions(prefs.getBoolean("iconControls",false));
        readingPane.setOnClickListener(v -> bar.setVisibility(bar.isShown() ? View.GONE : View.VISIBLE));
        if (saved!=null && saved.getBoolean("hidden")) bar.setVisibility(View.GONE);
        surface.post(() -> show(prefs.getInt(id+".index",0),prefs.getInt(id+".offset",0)));
    }

    private void bindActions(boolean icons) {
        LinearLayout actions=findViewById(R.id.readerActions);
        actions.removeAllViews();
        getLayoutInflater().inflate(icons ? R.layout.reader_icons : R.layout.reader_text,actions,true);
        findViewById(R.id.previous).setOnClickListener(v -> turn(-1));
        findViewById(R.id.next).setOnClickListener(v -> turn(1));
        findViewById(R.id.jump).setOnClickListener(v -> jump());
        findViewById(R.id.marks).setOnClickListener(v -> bookmarks());
        findViewById(R.id.optionsButton).setOnClickListener(v -> display());
        if (icons) {
            for (int i=0;i<actions.getChildCount();i++) {
                actions.getChildAt(i).setOnLongClickListener(v -> {
                    Toast.makeText(this,v.getContentDescription(),Toast.LENGTH_SHORT).show();
                    return true;
                });
            }
        }
    }

    // Observe gestures above the native scrolling view. Toolbar touches always go to its buttons.
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        int action=event.getActionMasked();
        if (action==MotionEvent.ACTION_DOWN && bar!=null) {
            int[] bounds=new int[2];
            bar.getLocationOnScreen(bounds);
            tracking=!bar.isShown() || event.getRawY()<bounds[1];
            intercepted=false;
            navigation.start(event.getX(),event.getY(),ViewConfiguration.get(this).getScaledTouchSlop());
        }
        if (action==MotionEvent.ACTION_CANCEL || event.getPointerCount()!=1) tracking=false;
        if (tracking && action==MotionEvent.ACTION_MOVE &&
                navigation.move(event.getX(),event.getY()) && !intercepted) {
            cancelScroll(event);
            intercepted=true;
        }
        if (tracking && action==MotionEvent.ACTION_UP) {
            tracking=false;
            int result=navigation.finish(event.getX(),event.getY(),surface.getWidth(),reversed);
            if (result!=Navigation.NONE) {
                if (!intercepted) cancelScroll(event);
                if (result==Navigation.TAP) readingPane.performClick();
                else turn(result);
                return true;
            }
        }
        return intercepted || super.dispatchTouchEvent(event);
    }

    private void cancelScroll(MotionEvent event) {
        MotionEvent cancel=MotionEvent.obtain(event);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
    }

    private void show(int target,int offset) {
        if (disposed || loading) return;
        loading=true;
        generation++;
        Pages.Page cached=window.get(target);
        if (cached!=null) {
            present(cached,target,offset);
            return;
        }
        status.setText("Opening "+location(target)+"…");
        final int w=surface.getWidth(), h=surface.getHeight();
        LibraryActivity.IO.execute(() -> {
            if (disposed) return;
            try {
                // The requested neighbor might already have been rendering when the swipe finished.
                Pages.Page completed=window.get(target);
                Pages.Page data=completed!=null ? completed : pages.load(target,w,h,wide);
                runOnUiThread(() -> present(data,target,offset));
            } catch (Exception | LinkageError | OutOfMemoryError e) {
                runOnUiThread(() -> {
                    if (disposed) return;
                    loading=false;
                    status.setText("Could not load "+location(target));
                    bar.setVisibility(View.VISIBLE);
                    new AlertDialog.Builder(this).setTitle("Cannot display "+location(target))
                            .setMessage("Check the file and available space. Use an unprotected book or a non-solid RAR4 comic.\n\n"+e.getClass().getSimpleName())
                            .setPositiveButton(android.R.string.ok,null).show();
                });
            }
        });
    }

    private void present(Pages.Page data,int target,int offset) {
        if (disposed) return;
        ready=false;
        index=target;
        count=data.count;
        window.display(target,data);
        if (pages.epub) {
            passages=new Passages(data.section,ink,prefs.getInt("font",20));
            passages.restore(prose,offset);
        } else {
            int scaled=(int)Math.min(65536,(double)scroll.getWidth()*data.bitmap.getHeight()/data.bitmap.getWidth());
            ViewGroup.LayoutParams lp=image.getLayoutParams();
            lp.height=wide ? Math.max(1,scaled) : scroll.getHeight();
            image.setLayoutParams(lp);
            image.setImageBitmap(data.bitmap);
        }
        status.setText(location(index)+" of "+count+"   ·   "+BookTitles.display(prefs,id));
        surface.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
            @Override public void onGlobalLayout() {
                surface.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                if (disposed) return;
                if (!pages.epub) scroll.scrollTo(0,Math.round(range()*(offset/10000f)));
                loading=false;
                ready=true;
                save();
                prepareNeighbors();
            }
        });
        surface.requestLayout();
    }

    private void prepareNeighbors() {
        if (!active || !ready || loading || disposed) return;
        int token=++generation;
        prepare(window.neighbor(true),token);
        prepare(window.neighbor(false),token);
    }

    private void prepare(int target,int token) {
        if (target<0 || target>=count || window.get(target)!=null) return;
        int w=surface.getWidth(), h=surface.getHeight(), epoch=memoryEpoch;
        LibraryActivity.IO.execute(() -> {
            if (disposed || !active || generation!=token || window.get(target)!=null) return;
            Runtime runtime=Runtime.getRuntime();
            long free=runtime.maxMemory()-runtime.totalMemory()+runtime.freeMemory();
            if (free < (16L<<20)) return;
            try {
                Pages.Page data=pages.load(target,w,h,wide);
                // A completed turn may still need this neighbor. A trim must never refill it.
                synchronized (window) {
                    if (!disposed && active && epoch==memoryEpoch) window.offer(target,data);
                }
            } catch (Exception | LinkageError ignored) {
                // Report a failure only if the reader actually requests this page.
            } catch (OutOfMemoryError lowMemory) {
                window.clear();
                closePages();
            }
        });
    }

    private String location(int n) { return (pages.epub ? "Section " : "Page ")+(n+1); }
    private int range() { return Math.max(0,page.getHeight()-scroll.getHeight()); }

    private int offset() {
        if (pages.epub) return passages.offset(prose);
        return Math.round(10000f*scroll.getScrollY()/Math.max(1,range()));
    }

    private void save() {
        if (ready) prefs.edit().putInt(id+".index",index).putInt(id+".offset",offset())
                .putInt(id+".count",count).apply();
    }

    private void turn(int direction) {
        if (!ready || loading) return;
        int target=index+direction;
        if (target>=0 && target<count) show(target,0);
        else Toast.makeText(this,direction<0 ? "Beginning of book" : "End of book",Toast.LENGTH_SHORT).show();
    }

    private void jump() {
        if (loading || count<1) return;
        EditText input=new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("1 – "+count);
        new AlertDialog.Builder(this).setTitle(pages.epub ? "Go to section" : "Go to page").setView(input)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton("Go",(d,i) -> {
                    try {
                        int n=Integer.parseInt(input.getText().toString());
                        if (n>0 && n<=count) { show(n-1,0); return; }
                    } catch (NumberFormatException ignored) {}
                    Toast.makeText(this,"Enter 1 to "+count,Toast.LENGTH_SHORT).show();
                }).show();
    }

    private void bookmarks() {
        if (!ready || loading) return;
        String key=id+".marks";
        Set<String> marks=new HashSet<>(prefs.getStringSet(key,Collections.emptySet()));
        List<String> sorted=new ArrayList<>(marks);
        Collections.sort(sorted);
        List<String> options=new ArrayList<>();
        options.add("Add current position");
        for (String mark : sorted) {
            int[] p=parse(mark);
            options.add(location(p[0])+(p[1]==0 ? "" : pages.epub ? "   ·   character "+p[1] : "   ·   "+p[1]/100+"%"));
        }
        new AlertDialog.Builder(this).setTitle("Bookmarks").setItems(options.toArray(new String[0]),(d,i) -> {
            if (i==0) {
                marks.add(String.format(Locale.US,"%08d:%08d",index,offset()));
                prefs.edit().putStringSet(key,marks).apply();
            } else {
                String mark=sorted.get(i-1);
                int[] p=parse(mark);
                new AlertDialog.Builder(this).setTitle(options.get(i))
                        .setPositiveButton("Open",(a,b) -> show(p[0],p[1]))
                        .setNeutralButton("Delete",(a,b) -> {
                            marks.remove(mark);
                            prefs.edit().putStringSet(key,marks).apply();
                        }).setNegativeButton(android.R.string.cancel,null).show();
            }
        }).show();
    }

    private static int[] parse(String mark) {
        String[] parts=mark.split(":");
        return new int[]{Integer.parseInt(parts[0]),Integer.parseInt(parts[1])};
    }

    private void display() {
        View form=getLayoutInflater().inflate(R.layout.display,null);
        Spinner paper=form.findViewById(R.id.paper);
        ArrayAdapter<String> choices=new ArrayAdapter<>(this,android.R.layout.simple_spinner_item,
                new String[]{"White paper","Warm paper","Night (invert PDFs)"});
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        paper.setAdapter(choices);
        paper.setSelection(prefs.getInt("paper",1));
        SeekBar font=form.findViewById(R.id.font), light=form.findViewById(R.id.light);
        font.setProgress(prefs.getInt("font",20)-14);
        light.setProgress(prefs.getInt("light",0));
        CheckBox gray=form.findViewById(R.id.gray), fit=form.findViewById(R.id.wide), rtl=form.findViewById(R.id.rtl);
        CheckBox icons=form.findViewById(R.id.iconControls);
        icons.setChecked(prefs.getBoolean("iconControls",false));
        gray.setChecked(prefs.getBoolean("gray",true));
        fit.setChecked(wide);
        rtl.setChecked(reversed);
        new AlertDialog.Builder(this).setTitle("Reading display").setView(form)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,i) -> {
                    // Swapping just the toolbar keeps the current page and prepared neighbors intact.
                    boolean reload = paper.getSelectedItemPosition()!=prefs.getInt("paper",1)
                            || font.getProgress()+14!=prefs.getInt("font",20)
                            || light.getProgress()!=prefs.getInt("light",0)
                            || gray.isChecked()!=prefs.getBoolean("gray",true)
                            || fit.isChecked()!=wide;
                    save();
                    prefs.edit().putBoolean("iconControls",icons.isChecked())
                            .putInt("paper",paper.getSelectedItemPosition()).putInt("font",font.getProgress()+14)
                            .putInt("light",light.getProgress()).putBoolean("gray",gray.isChecked())
                            .putBoolean("wide",fit.isChecked()).putBoolean("rtl",rtl.isChecked()).apply();
                    if (reload) recreate();
                    else {
                        reversed=rtl.isChecked();
                        bindActions(icons.isChecked());
                    }
                }).show();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        save();
        out.putBoolean("hidden",!bar.isShown());
        super.onSaveInstanceState(out);
    }

    @Override protected void onResume() {
        super.onResume();
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        active=true;
        prepareNeighbors();
    }

    @Override protected void onPause() {
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        active=false;
        generation++;
        save();
        super.onPause();
    }

    private void closePages() {
        try { pages.close(); } catch (IOException ignored) {}
    }

    private void releasePreparedPages() {
        generation++;
        synchronized (window) {
            memoryEpoch++;
            window.clear();
        }
        // Native Pdfium and archive handles are confined to the same serial worker as load().
        LibraryActivity.IO.execute(this::closePages);
    }

    @Override public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (level>=TRIM_MEMORY_RUNNING_LOW) releasePreparedPages();
    }

    @Override public void onLowMemory() {
        super.onLowMemory();
        releasePreparedPages();
    }

    @Override protected void onDestroy() {
        disposed=true;
        releasePreparedPages();
        super.onDestroy();
    }
}
