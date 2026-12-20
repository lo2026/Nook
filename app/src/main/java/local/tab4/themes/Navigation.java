package local.tab4.themes;

/** A turn depends on distance, never on fling velocity or the tap location. */
final class Navigation {
    static final int NONE = 0, TAP = 2;
    private float startX, startY, vertical, travel;
    private int slop;
    private boolean verticalDrag;

    void start(float x, float y, int slop) {
        startX = x;
        startY = y;
        this.slop = slop;
        travel = vertical = 0;
        verticalDrag = false;
    }

    boolean move(float x, float y) {
        float dx = Math.abs(x - startX);
        vertical = Math.max(vertical, Math.abs(y - startY));
        travel = Math.max(travel, Math.max(dx, vertical));
        if (vertical > slop && vertical >= dx) verticalDrag = true;
        return !verticalDrag && dx > slop && dx > 2 * vertical;
    }

    int finish(float x, float y, int width, boolean reverse) {
        boolean horizontal = move(x, y);
        if (travel <= slop) return TAP;
        float dx = x - startX;
        if (!horizontal || width <= 0 || Math.abs(dx) < width / 3f) return NONE;
        return (dx < 0 ? 1 : -1) * (reverse ? -1 : 1);
    }
}
