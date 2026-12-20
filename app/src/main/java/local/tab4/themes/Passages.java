package local.tab4.themes;

import android.text.Layout;
import android.view.*;
import android.widget.*;

final class Passages extends BaseAdapter {
    private final Section section;
    private final int ink, size;

    Passages(Section section,int ink,int size) {
        this.section=section;
        this.ink=ink;
        this.size=size;
    }

    @Override public int getCount() { return section.size(); }
    @Override public String getItem(int position) { return section.passage(position); }
    @Override public long getItemId(int position) { return position; }

    @Override public View getView(int position, View recycled, ViewGroup parent) {
        TextView row = (TextView) recycled;
        if (row == null) {
            row = (TextView) LayoutInflater.from(parent.getContext()).inflate(R.layout.passage,parent,false);
            row.setTextSize(size);
            row.setTextColor(ink);
        }
        row.setText(getItem(position));
        return row;
    }

    int offset(ListView list) {
        int first = list.getFirstVisiblePosition();
        for (int i=0; i<list.getChildCount(); i++) {
            TextView row = (TextView) list.getChildAt(i);
            int y = list.getPaddingTop() - row.getTop();
            if (y >= row.getHeight()) continue;
            Layout layout = row.getLayout();
            int line = layout.getLineForVertical(Math.max(0,y));
            return section.start(first+i) + layout.getLineStart(line);
        }
        return 0;
    }

    void restore(ListView list,int offset) {
        int position = section.rowAt(offset);
        list.setAdapter(this);
        list.setSelectionFromTop(position,0);
        if (offset <= section.start(position)) return;
        // Measure only the destination row to map a saved character to its new line.
        TextView row=(TextView)getView(position,null,list);
        int width=list.getWidth()-list.getPaddingLeft()-list.getPaddingRight();
        row.measure(View.MeasureSpec.makeMeasureSpec(Math.max(1,width),View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        Layout layout=row.getLayout();
        int line=layout.getLineForOffset(Math.min(row.length(),offset-section.start(position)));
        list.setSelectionFromTop(position,-layout.getLineTop(line));
    }
}
