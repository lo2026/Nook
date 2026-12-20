package local.tab4.themes;

/** KitKat decoders round inSampleSize down to a power of two. */
final class ImageSizing {
    static int sample(int width,int height,int viewportWidth,int viewportHeight,boolean fitWidth) {
        int factor=1;
        double scale=Math.max(1,viewportWidth)/(double)width;
        if (!fitWidth) scale=Math.min(scale,Math.max(1,viewportHeight)/(double)height);
        // Keep enough pixels for the display whenever the memory and texture limits allow.
        while (factor*2.0*scale<=1.0) factor*=2;
        while (true) {
            long w=(width+(long)factor-1)/factor, h=(height+(long)factor-1)/factor;
            if (w*h<=3000000 && w<=4096 && h<=4096) return factor;
            factor*=2;
        }
    }
}
