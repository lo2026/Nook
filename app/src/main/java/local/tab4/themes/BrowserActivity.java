package local.tab4.themes;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

public final class BrowserActivity extends Activity {
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private Future<?> task;
    private int generation;
    private String root, path, label;
    private boolean searching;
    private TextView heading, empty;
    private Button search;
    private ListView list;

    private static final class Entry {
        final File file;
        final String title, detail;
        final boolean directory;
        Entry(File file, String title, String detail, boolean directory) {
            this.file = file;
            this.title = title;
            this.detail = detail;
            this.directory = directory;
        }
    }

    @Override protected void onCreate(Bundle state) {
        boolean dark = getSharedPreferences("shelf", MODE_PRIVATE).getBoolean("dark", false);
        setTheme(dark ? android.R.style.Theme_DeviceDefault : android.R.style.Theme_DeviceDefault_Light);
        super.onCreate(state);
        setContentView(R.layout.browser);
        if (getActionBar() != null) getActionBar().setDisplayHomeAsUpEnabled(true);
        heading = findViewById(R.id.path);
        search = findViewById(R.id.search);
        empty = findViewById(R.id.empty);
        list = findViewById(R.id.files);
        list.setEmptyView(empty);
        search.setOnClickListener(v -> { searching = true; load(); });
        list.setOnItemClickListener((parent, view, position, id) -> {
            Entry entry = (Entry) parent.getItemAtPosition(position);
            if (entry.directory) {
                path = entry.file.getPath();
                if (root == null) {
                    root = path;
                    label = entry.title;
                }
                load();
            } else {
                // Only the calling activity in this application receives the local URI.
                setResult(RESULT_OK, new Intent().setData(Uri.fromFile(entry.file)));
                finish();
            }
        });
        if (state != null) {
            root = state.getString("root");
            path = state.getString("path");
            label = state.getString("label");
            searching = state.getBoolean("search");
        }
        load();
    }

    private void addLocation(ArrayList<Entry> rows, Set<String> seen, File directory, int title) {
        try {
            File file = directory.getCanonicalFile();
            if (file.isDirectory() && seen.add(file.getPath()))
                rows.add(new Entry(file, getString(title), file.getPath(), true));
        } catch (IOException | SecurityException ignored) {
            // A removable volume can disappear during enumeration.
        }
    }

    private ArrayList<Entry> locations() {
        ArrayList<Entry> rows = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        addLocation(rows, seen, Environment.getExternalStorageDirectory(), R.string.internal);
        addLocation(rows, seen, Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), R.string.downloads);
        // KitKat reports app-specific paths on each mounted volume. Walk up
        // only when the expected Android/data/<package>/files suffix matches.
        String suffix = "/Android/data/" + getPackageName() + "/files";
        for (File dir : getExternalFilesDirs(null)) {
            if (dir == null || !dir.getPath().endsWith(suffix)) continue;
            String base = dir.getPath().substring(0,dir.getPath().length()-suffix.length());
            if (!base.isEmpty()) addLocation(rows, seen, new File(base), R.string.card);
        }
        addLocation(rows, seen, new File("/storage/extSdCard"), R.string.card);
        return rows;
    }

    private void load() {
        if (task != null) task.cancel(true);
        final int token = ++generation;
        final String folder = path;
        final boolean recursive = searching;
        String title = path == null ? getString(R.string.storage) : label + path.substring(root.length());
        heading.setText(recursive ? getString(R.string.search_results) + " · " + title : title);
        search.setVisibility(folder == null || recursive ? View.GONE : View.VISIBLE);
        list.setAdapter(null);
        empty.setText(recursive ? R.string.searching : R.string.loading);
        task = worker.submit(() -> {
            ArrayList<Entry> rows = new ArrayList<>();
            int notice = 0;
            int noItems = recursive ? R.string.no_results : R.string.no_files;
            try {
                if (folder == null) {
                    rows.addAll(locations());
                    noItems = R.string.no_access;
                } else {
                    BookFiles files = BookFiles.list(new File(folder), recursive);
                    if (files.truncated) notice = R.string.truncated;
                    else if (files.incomplete) notice = R.string.partial;
                    for (File file : files.items) {
                        if (Thread.interrupted()) return;
                        boolean directory = file.isDirectory();
                        String detail = directory ? getString(R.string.folder) : file.getParent();
                        rows.add(new Entry(file,file.getName(),detail,directory));
                    }
                }
            } catch (InterruptedException stopped) {
                return;
            } catch (IOException | SecurityException failure) {
                noItems = R.string.no_access;
            }
            final int message = notice, placeholder = noItems;
            runOnUiThread(() -> {
                if (token != generation || isDestroyed()) return;
                empty.setText(placeholder);
                if (message != 0) Toast.makeText(this,message,Toast.LENGTH_LONG).show();
                list.setAdapter(new ArrayAdapter<Entry>(this,android.R.layout.simple_list_item_2,
                        android.R.id.text1,rows) {
                    @Override public View getView(int i, View row, ViewGroup parent) {
                        if (row == null) row = getLayoutInflater().inflate(android.R.layout.simple_list_item_2,parent,false);
                        TextView title = row.findViewById(android.R.id.text1);
                        TextView detail = row.findViewById(android.R.id.text2);
                        title.setText(rows.get(i).title);
                        detail.setText(rows.get(i).detail);
                        return row;
                    }
                });
            });
        });
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == android.R.id.home) { onBackPressed(); return true; }
        return super.onOptionsItemSelected(item);
    }

    @Override public void onBackPressed() {
        if (searching) searching = false;
        else if (path == null) { finish(); return; }
        else if (path.equals(root)) path = root = label = null;
        else path = new File(path).getParent();
        load();
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putString("root",root);
        out.putString("path",path);
        out.putString("label",label);
        out.putBoolean("search",searching);
        super.onSaveInstanceState(out);
    }

    @Override protected void onDestroy() {
        generation++;
        worker.shutdownNow();
        super.onDestroy();
    }
}
