package local.tab4.themes;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;

public final class LibraryActivity extends Activity {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    private SharedPreferences prefs;
    private final ArrayList<String> ids = new ArrayList<>();
    private ArrayAdapter<String> rows;
    private TextView empty;
    private int mode;
    private final ArrayDeque<String> pending = new ArrayDeque<>();
    private boolean indexing;
    private volatile boolean visible;

    @Override public void onCreate(Bundle state) {
        prefs = getSharedPreferences("shelf", MODE_PRIVATE);
        setTheme(prefs.getBoolean("dark", false) ? R.style.LibraryDark : R.style.LibraryLight);
        super.onCreate(state);
        setContentView(R.layout.library);
        mode = prefs.getInt("sort", 0);
        if (getActionBar() != null) getActionBar().setSubtitle("Library");
        Spinner sort = findViewById(R.id.sort);
        ArrayAdapter<String> choices = new ArrayAdapter<>(this, android.R.layout.simple_spinner_item,
                new String[]{"Recently opened", "Title", "Favorites"});
        choices.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        sort.setAdapter(choices);
        sort.setSelection(mode);
        sort.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View v, int i, long id) {
                mode = i;
                prefs.edit().putInt("sort", i).apply();
                refresh();
            }
        });
        empty = findViewById(R.id.empty);
        ListView list = findViewById(R.id.books);
        list.setEmptyView(empty);
        rows = new ArrayAdapter<String>(this, R.layout.book_row, android.R.id.text1, ids) {
            @Override public View getView(int position, View view, ViewGroup parent) {
                View row = super.getView(position, view, parent);
                String id = ids.get(position);
                TextView title = row.findViewById(android.R.id.text1);
                TextView info = row.findViewById(android.R.id.text2);
                TextView filename = row.findViewById(R.id.filename);
                String original = prefs.getString(id,"");
                String display = BookTitles.display(prefs,id);
                title.setText((prefs.getBoolean(id+".star", false) ? "★  " : "") + display);
                filename.setText(original);
                filename.setVisibility(display.equals(original) ? View.GONE : View.VISIBLE);
                int count = prefs.getInt(id+".count", 0);
                String progress = count == 0 ? "Unread" : (id.endsWith(".epub") ? "Section " : "Page ")
                        + (1 + prefs.getInt(id+".index", 0)) + " of " + count;
                info.setText(progress + "     ·     " + prefs.getStringSet(id+".marks", Collections.emptySet()).size() + " bookmarks");
                return row;
            }
        };
        list.setAdapter(rows);
        list.setOnItemClickListener((p,v,i,n) -> {
            String id = ids.get(i);
            prefs.edit().putLong(id+".time", System.currentTimeMillis()).apply();
            startActivity(new Intent(this, ReaderActivity.class).putExtra("id", id));
        });
        list.setOnItemLongClickListener((p,v,i,n) -> { manage(ids.get(i)); return true; });
        findViewById(R.id.add).setOnClickListener(v ->
                startActivityForResult(new Intent(this, BrowserActivity.class), 2));
    }

    private void pick(String action) {
        try {
            startActivityForResult(new Intent(action).setType("*/*")
                    .addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_LOCAL_ONLY, true), 1);
        } catch (ActivityNotFoundException e) {
            if (Intent.ACTION_OPEN_DOCUMENT.equals(action)) pick(Intent.ACTION_GET_CONTENT);
            else toast("No file picker found.");
        }
    }

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        menu.add(R.string.theme_title).setOnMenuItemClickListener(item -> {
            boolean dark = prefs.getBoolean("dark", false);
            new AlertDialog.Builder(this).setTitle(R.string.theme_title)
                    .setSingleChoiceItems(R.array.themes, dark ? 1 : 0, (dialog, which) -> {
                        dialog.dismiss();
                        if (dark != (which == 1)) {
                            prefs.edit().putBoolean("dark", which == 1).apply();
                            recreate();
                        }
                    }).setNegativeButton(android.R.string.cancel, null).show();
            return true;
        });
        menu.add("System file picker").setOnMenuItemClickListener(item -> { pick(Intent.ACTION_OPEN_DOCUMENT); return true; });
        menu.add("Other file picker").setOnMenuItemClickListener(item -> { pick(Intent.ACTION_GET_CONTENT); return true; });
        menu.add("Help").setOnMenuItemClickListener(item -> {
            new AlertDialog.Builder(this).setTitle("Library").setMessage(R.string.help_text)
                    .setPositiveButton(android.R.string.ok, null).show();
            return true;
        });
        menu.add("About").setOnMenuItemClickListener(item -> {
            new AlertDialog.Builder(this).setTitle(R.string.about_title)
                    .setIcon(android.R.drawable.ic_dialog_info)
                    .setMessage(getString(R.string.about_message, BuildConfig.VERSION_NAME))
                    .setPositiveButton(android.R.string.ok, null).show();
            return true;
        });
        return true;
    }

    @Override protected void onResume() {
        super.onResume();
        visible = true;
        refresh();
        // Pick up imports still finishing across a rotation before starting the title queue.
        IO.execute(() -> runOnUiThread(() -> {
            if (visible && !isDestroyed()) {
                refresh();
                indexTitles();
            }
        }));
    }

    @Override protected void onPause() {
        visible = false;
        pending.clear();
        super.onPause();
    }

    private void indexTitles() {
        if (!visible) return;
        pending.clear();
        // Visible rows first. Older libraries need no re-import or bookmark migration.
        for (String id : ids) if (!prefs.contains(id+BookTitles.META)) pending.add(id);
        if (mode == 2) {
            for (String id : prefs.getStringSet("books", Collections.emptySet()))
                if (!prefs.getBoolean(id+".star",false) && !prefs.contains(id+BookTitles.META)) pending.add(id);
        }
        lookupNext();
    }

    private void lookupNext() {
        if (indexing || !visible || pending.isEmpty()) return;
        indexing = true;
        String id = pending.remove();
        // Submit just one lookup so a book open or import never waits behind the whole library.
        IO.execute(() -> {
            if (visible && prefs.contains(id) && !prefs.contains(id+BookTitles.META)) {
                String title = BookTitles.read(getApplicationContext(),id);
                prefs.edit().putString(id+BookTitles.META,title).apply();
            }
            runOnUiThread(() -> {
                indexing = false;
                if (!visible || isDestroyed()) return;
                if (pending.isEmpty() && mode != 0) refresh();
                else rows.notifyDataSetChanged();
                lookupNext();
            });
        });
    }

    private void refresh() {
        ids.clear();
        for (String id : prefs.getStringSet("books", Collections.emptySet()))
            if (mode != 2 || prefs.getBoolean(id+".star", false)) ids.add(id);
        if (mode==0) {
            Collections.sort(ids, (a,b) -> Long.compare(prefs.getLong(b+".time",0),prefs.getLong(a+".time",0)));
        } else {
            // Freeze sort keys in case metadata arrives while sorting.
            Map<String,String> names = new HashMap<>();
            for (String id : ids) names.put(id, BookTitles.display(prefs,id));
            Collections.sort(ids, (a,b) -> {
                int order = Books.compare(names.get(a),names.get(b));
                return order!=0 ? order : a.compareTo(b);
            });
        }
        empty.setText(mode == 2 ? "Long press a book to add it to Favorites."
                : "Import a book to start reading.\n\nEPUB, PDF, CBZ or CBR\n\nUse trusted files only. A copy will be saved on this tablet.");
        rows.notifyDataSetChanged();
    }

    private void manage(String id) {
        boolean star = prefs.getBoolean(id+".star", false);
        new AlertDialog.Builder(this).setTitle(BookTitles.display(prefs,id))
                .setItems(new String[]{star ? "Remove from favorites" : "Add to favorites", "Edit title…", "Remove book…"}, (d,i) -> {
                    if (i == 0) {
                        prefs.edit().putBoolean(id+".star", !star).apply();
                        refresh();
                    } else if (i == 1) {
                        editTitle(id);
                    } else new AlertDialog.Builder(this).setMessage("Delete this copy and its bookmarks? The original file will stay in place.")
                            .setNegativeButton(android.R.string.cancel,null)
                            .setPositiveButton("Remove",(dialog,button) -> IO.execute(() -> {
                                File file = getFileStreamPath(id);
                                if (file.exists() && !file.delete()) { toast("Could not remove copy."); return; }
                                Set<String> books = new HashSet<>(prefs.getStringSet("books", Collections.emptySet()));
                                books.remove(id);
                                SharedPreferences.Editor edit = prefs.edit().putStringSet("books", books);
                                for (String key : prefs.getAll().keySet()) if (key.startsWith(id)) edit.remove(key);
                                edit.apply();
                                runOnUiThread(this::refresh);
                            })).show();
                }).show();
    }

    private void editTitle(String id) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(300)});
        input.setText(BookTitles.display(prefs,id));
        input.selectAll();
        new AlertDialog.Builder(this).setTitle("Edit title")
                .setMessage("File: " + prefs.getString(id,"") + "\n\nOnly the library name changes.")
                .setView(input)
                .setPositiveButton("Save", (dialog,which) -> setTitleFor(id,input.getText().toString().trim()))
                .setNeutralButton("Automatic", (dialog,which) -> setTitleFor(id,""))
                .setNegativeButton(android.R.string.cancel,null).show();
    }

    private void setTitleFor(String id,String custom) {
        SharedPreferences.Editor editor = prefs.edit();
        if (custom.isEmpty()) editor.remove(id+BookTitles.CUSTOM);
        else editor.putString(id+BookTitles.CUSTOM,custom);
        editor.apply();
        refresh();
    }

    private void toast(String message) {
        runOnUiThread(() -> Toast.makeText(getApplicationContext(), message, Toast.LENGTH_LONG).show());
    }

    @Override protected void onActivityResult(int request, int result, Intent intent) {
        super.onActivityResult(request,result,intent);
        if (result != RESULT_OK || intent == null || intent.getData() == null) return;
        Uri uri = intent.getData();
        toast("Copying to library…");
        IO.execute(() -> {
            File copy = null;
            try {
                String name = uri.getLastPathSegment();
                if (ContentResolver.SCHEME_CONTENT.equals(uri.getScheme())) {
                    try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null,null,null)) {
                        if (c != null && c.moveToFirst() && !c.isNull(0)) name = c.getString(0);
                    }
                } else if (!ContentResolver.SCHEME_FILE.equals(uri.getScheme())) {
                    throw new IOException("Choose a local file.");
                }
                if (!BookFiles.supported(name))
                    throw new IOException("Choose an EPUB, PDF, CBZ or CBR file.");
                String id = UUID.randomUUID() + name.substring(name.lastIndexOf('.')).toLowerCase(Locale.US);
                copy = getFileStreamPath(id);
                long budget = Math.min(512L << 20, getFilesDir().getUsableSpace() - (48L << 20));
                try (InputStream in = getContentResolver().openInputStream(uri);
                     FileOutputStream out = new FileOutputStream(copy)) {
                    if (in == null || Books.copy(in,out,budget) == 0) throw new IOException("Empty file.");
                }
                Set<String> books = new HashSet<>(prefs.getStringSet("books", Collections.emptySet()));
                books.add(id);
                prefs.edit().putStringSet("books",books).putString(id,name)
                        .putLong(id+".time",System.currentTimeMillis()).apply();
                copy = null;
                prefs.edit().putInt("sort",0).apply();
                runOnUiThread(() -> {
                    if (!isDestroyed()) {
                        ((Spinner)findViewById(R.id.sort)).setSelection(0);
                        mode = 0;
                        refresh();
                        indexTitles();
                    }
                });
                toast("Book imported.");
            } catch (Exception e) {
                toast("Import failed. " + e.getMessage());
            } finally {
                if (copy != null) copy.delete();
            }
        });
    }
}
