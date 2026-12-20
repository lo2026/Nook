package local.tab4.themes;

import android.app.*;
import android.content.SharedPreferences;
import android.graphics.*;
import android.os.Bundle;
import android.text.InputType;
import android.text.Layout;
import android.view.*;
import android.widget.*;
import java.io.IOException;
import java.util.*;

public final class ReaderActivity extends Activity {
    private SharedPreferences prefs;
    private String id;
    private Pages pages;
    private ScrollView scroll;
    private TextView prose, status;
    private ImageView image;
    private View bar, page;
    private GestureDetector gestures;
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
        scroll.setContentDescription("Toggle reading controls");
        bar=findViewById(R.id.bar);
        wide=prefs.getBoolean("wide",false);
        reversed=prefs.getBoolean("rtl",false);
        int white=paper==1 ? 0xfff6efd9 : Color.WHITE;
        int ink=paper==2 ? 0xffdddddd : Color.BLACK;
        scroll.setBackgroundColor(paper==2 ? 0xff151515 : white);
        prose.setTextColor(ink);
        prose.setTextSize(prefs.getInt("font",20));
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
        findViewById(R.id.previous).setOnClickListener(v -> turn(-1));
        findViewById(R.id.next).setOnClickListener(v -> turn(1));
        findViewById(R.id.jump).setOnClickListener(v -> jump());
        findViewById(R.id.marks).setOnClickListener(v -> bookmarks());
        findViewById(R.id.optionsButton).setOnClickListener(v -> display());
        gestures=new GestureDetector(this,new GestureDetector.SimpleOnGestureListener() {
            @Override public boolean onDown(MotionEvent e) { return true; }
            @Override public boolean onSingleTapUp(MotionEvent e) {
                float x=e.getX()/scroll.getWidth();
                if (x>.30f && x<.70f) scroll.performClick();
                else turn((x<.5f ? -1 : 1)*(reversed ? -1 : 1));
                return true;
            }
        });
        scroll.setOnClickListener(v -> bar.setVisibility(bar.isShown() ? View.GONE : View.VISIBLE));
        if (saved!=null && saved.getBoolean("hidden")) bar.setVisibility(View.GONE);
        scroll.post(() -> show(prefs.getInt(id+".index",0),prefs.getInt(id+".offset",0)));
    }

    // Observe taps without consuming the ScrollView's drag or fling events.
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (gestures!=null) {
            if (event.getActionMasked()==MotionEvent.ACTION_DOWN) {
                int[] origin=new int[2];
                bar.getLocationOnScreen(origin);
                tracking=!bar.isShown() || event.getRawY()<origin[1];
            }
            if (tracking) gestures.onTouchEvent(event);
        }
        return super.dispatchTouchEvent(event);
    }
    private boolean tracking;

    private void show(int target,int offset) {
        if (disposed || loading) return;
        loading=true;
        status.setText("Opening…");
        int w=scroll.getWidth(), h=scroll.getHeight();
        LibraryActivity.IO.execute(() -> {
            if (disposed) return;
            try {
                Pages.Page data=pages.load(target,w,h,wide);
                runOnUiThread(() -> {
                    if (disposed) return;
                    ready=false;
                    index=target;
                    count=data.count;
                    if (pages.epub) prose.setText(data.text);
                    else {
                        int scaled=(int)Math.min(65536, (double)w*data.bitmap.getHeight()/data.bitmap.getWidth());
                        ViewGroup.LayoutParams lp=image.getLayoutParams();
                        lp.height=wide ? Math.max(1,scaled) : h;
                        image.setLayoutParams(lp);
                        image.setImageBitmap(data.bitmap);
                    }
                    // Wait until the new text has a Layout before resolving the saved character.
                    page.getViewTreeObserver().addOnGlobalLayoutListener(new ViewTreeObserver.OnGlobalLayoutListener() {
                        @Override public void onGlobalLayout() {
                            page.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                            if (disposed) return;
                            int y=offset<0 ? range() : Math.round(range()*(offset/10000f));
                            if (pages.epub && offset>=0) {
                                Layout layout=prose.getLayout();
                                y=offset==0 ? 0 : prose.getPaddingTop()+layout.getLineTop(
                                        layout.getLineForOffset(Math.min(offset,prose.length())));
                            }
                            scroll.scrollTo(0,y);
                            loading=false;
                            ready=true;
                            status.setText(prefs.getString(id,"")+"   ·   "+location(index)+" of "+count);
                            save();
                        }
                    });
                    page.requestLayout();
                });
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

    private String location(int n) { return (pages.epub ? "Section " : "Page ")+(n+1); }
    private int range() { return Math.max(0,page.getHeight()-scroll.getHeight()); }

    private int offset() {
        if (!pages.epub) return Math.round(10000f*scroll.getScrollY()/Math.max(1,range()));
        Layout layout=prose.getLayout();
        if (layout==null) return 0;
        return layout.getLineStart(layout.getLineForVertical(Math.max(0,scroll.getScrollY()-prose.getPaddingTop())));
    }

    private void save() {
        if (ready) prefs.edit().putInt(id+".index",index).putInt(id+".offset",offset())
                .putInt(id+".count",count).apply();
    }

    private void turn(int direction) {
        if (!ready || loading) return;
        bar.setVisibility(View.GONE);
        int y=scroll.getScrollY();
        if ((direction<0 && y>0) || (direction>0 && y<range())) {
            scroll.scrollBy(0,direction*Math.max(1,scroll.getHeight()-prose.getLineHeight()));
            save();
        } else if (index+direction>=0 && index+direction<count) {
            show(index+direction,direction<0 ? -1 : 0);
        } else Toast.makeText(this,direction<0 ? "Beginning of book" : "End of book",Toast.LENGTH_SHORT).show();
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
        gray.setChecked(prefs.getBoolean("gray",true));
        fit.setChecked(wide);
        rtl.setChecked(reversed);
        new AlertDialog.Builder(this).setTitle("Reading display").setView(form)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(android.R.string.ok,(d,i) -> {
                    save();
                    prefs.edit().putInt("paper",paper.getSelectedItemPosition()).putInt("font",font.getProgress()+14)
                            .putInt("light",light.getProgress()).putBoolean("gray",gray.isChecked())
                            .putBoolean("wide",fit.isChecked()).putBoolean("rtl",rtl.isChecked()).apply();
                    recreate();
                }).show();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        save();
        out.putBoolean("hidden",!bar.isShown());
        super.onSaveInstanceState(out);
    }

    @Override protected void onPause() { save(); super.onPause(); }
    @Override protected void onDestroy() {
        disposed=true;
        LibraryActivity.IO.execute(() -> { try { pages.close(); } catch (IOException ignored) {} });
        super.onDestroy();
    }
}
