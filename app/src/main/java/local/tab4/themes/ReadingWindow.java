package local.tab4.themes;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/** One displayed item and at most two neighbors. Never hold the lock during decoding. */
final class ReadingWindow<T extends ReadingWindow.Item> {
    interface Item { int bytes(); }

    private final Map<Integer,T> items = new HashMap<>();
    private final long budget;
    private int center = -1;
    private int direction = 1;

    ReadingWindow(long budget) { this.budget = budget; }

    synchronized T get(int index) { return items.get(index); }

    synchronized void display(int index, T item) {
        if (index != center) direction = index > center ? 1 : -1;
        center = index;
        items.put(index,item);
        Iterator<Integer> it = items.keySet().iterator();
        while (it.hasNext()) if (Math.abs(it.next()-center)>1) it.remove();
        trim();
    }

    synchronized int neighbor(boolean ahead) {
        return center + (ahead ? direction : -direction);
    }

    synchronized void offer(int index,T item) {
        if (Math.abs(index-center)!=1) return;
        if (item.bytes()>budget) { items.remove(index); return; }
        items.put(index,item);
        trim();
    }

    private void trim() {
        long total = 0;
        for (Map.Entry<Integer,T> entry : items.entrySet())
            if (entry.getKey()!=center) total += entry.getValue().bytes();
        if (total > budget) {
            T behind = items.remove(neighbor(false));
            if (behind != null) total -= behind.bytes();
            if (total > budget) items.remove(neighbor(true));
        }
    }

    synchronized void clear() { items.clear(); }
}
