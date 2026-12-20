package local.tab4.themes;

import android.content.Context;
import android.graphics.*;
import android.os.ParcelFileDescriptor;
import android.text.Html;
import com.shockwave.pdfium.*;
import java.io.*;

final class Pages implements Closeable {
    final boolean epub;
    private final File file;
    private final Context context;
    private Books archive;

    static final class Page {
        final int count;
        Bitmap bitmap;
        String text;
        Page(int count) { this.count = count; }
    }

    Pages(Context context, String id) {
        this.context = context.getApplicationContext();
        file = context.getFileStreamPath(id);
        epub = id.endsWith(".epub");
    }

    Page load(int index, int width, int height, boolean fitWidth) throws Exception {
        if (file.getName().endsWith(".pdf")) return pdf(index,width,height,fitWidth);
        if (archive==null) archive=Books.open(file);
        Page page = new Page(archive.size());
        if (epub) {
            page.text = Html.fromHtml(archive.chapter(index)).toString().trim();
            if (page.text.isEmpty()) page.text = "[No readable text in this section]";
            return page;
        }
        File tmp = File.createTempFile("page", ".image",context.getCacheDir());
        try {
            archive.image(index,tmp);
            BitmapFactory.Options o = new BitmapFactory.Options();
            o.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(tmp.getPath(),o);
            if (o.outWidth<=0 || o.outHeight<=0) throw new IOException("Unsupported comic image.");
            o.inJustDecodeBounds=false;
            o.inSampleSize=1;
            while ((long)(o.outWidth/o.inSampleSize)*(o.outHeight/o.inSampleSize)>3000000
                    || Math.max(o.outWidth,o.outHeight)/o.inSampleSize>4096) o.inSampleSize*=2;
            o.inPreferredConfig=Bitmap.Config.RGB_565;
            page.bitmap=BitmapFactory.decodeFile(tmp.getPath(),o);
            if (page.bitmap==null) throw new IOException("Cannot decode comic image.");
            return page;
        } finally { tmp.delete(); }
    }

    // Pdfium retains open native pages until document close. Bound this to one page.
    private Page pdf(int index,int width,int height,boolean fitWidth) throws IOException {
        PdfiumCore core = new PdfiumCore(context);
        ParcelFileDescriptor fd = ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_READ_ONLY);
        PdfDocument doc = null;
        try {
            doc=core.newDocument(fd);
            Page page = new Page(core.getPageCount(doc));
            if (index>=page.count) throw new IOException("Invalid PDF page.");
            core.openPage(doc,index);
            int w=core.getPageWidthPoint(doc,index), h=core.getPageHeightPoint(doc,index);
            if (w<=0 || h<=0) throw new IOException("Invalid PDF dimensions.");
            double scale=Math.min(width/(double)w, 4096.0/Math.max(w,h));
            if (!fitWidth) scale=Math.min(scale,height/(double)h);
            scale=Math.min(scale,Math.sqrt(2400000.0/w/h));
            int x=Math.max(1,(int)(w*scale)), y=Math.max(1,(int)(h*scale));
            page.bitmap=Bitmap.createBitmap(x,y,Bitmap.Config.ARGB_8888);
            page.bitmap.eraseColor(Color.WHITE);
            core.renderPageBitmap(doc,page.bitmap,index,0,0,x,y);
            return page;
        } finally {
            if (doc!=null) core.closeDocument(doc);
            else fd.close();
        }
    }

    @Override public void close() throws IOException {
        if (archive!=null) archive.close();
    }
}
