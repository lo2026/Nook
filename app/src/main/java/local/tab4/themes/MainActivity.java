package local.tab4.themes;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Parcelable;
import android.util.SparseArray;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.ListView;
import android.widget.RadioGroup;
import android.widget.TextView;

public final class MainActivity extends Activity implements View.OnClickListener {
    private boolean holo;
    private View controls;
    private int themeName;

    @Override protected void onCreate(Bundle state) {
        holo = getPreferences(MODE_PRIVATE).getBoolean("holo", false);
        setTheme(holo ? android.R.style.Theme_Holo_Light
                      : android.R.style.Theme_DeviceDefault_Light);
        super.onCreate(state);
        setContentView(R.layout.main);
        themeName = holo ? R.string.holo : R.string.device;
        if (getActionBar() != null) getActionBar().setSubtitle(themeName);

        ListView list = (ListView) findViewById(R.id.list);
        list.setItemsCanFocus(true);
        controls = getLayoutInflater().inflate(R.layout.controls, list, false);
        ((TextView) controls.findViewById(R.id.theme)).setText(themeName);
        controls.findViewById(R.id.change).setOnClickListener(this);
        controls.findViewById(R.id.dialog).setOnClickListener(this);
        list.addHeaderView(controls, null, false);
        String[] rows = new String[24];
        for (int i = 0; i < rows.length; i++) rows[i] = getString(R.string.row, i + 1);
        list.setAdapter(new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_single_choice, rows));
        if (state != null) {
            controls.restoreHierarchyState(state.<Parcelable>getSparseParcelableArray("controls"));
            ((RadioGroup) controls.findViewById(R.id.group)).check(state.getInt("radio"));
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        // ListView saves scroll and choice state, but its header may be off screen.
        SparseArray<Parcelable> values = new SparseArray<Parcelable>();
        controls.saveHierarchyState(values);
        state.putSparseParcelableArray("controls", values);
        state.putInt("radio", ((RadioGroup) controls.findViewById(R.id.group)).getCheckedRadioButtonId());
    }

    @Override public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.actions, menu);
        return true;
    }

    @Override public boolean onOptionsItemSelected(MenuItem item) {
        return perform(item.getItemId()) || super.onOptionsItemSelected(item);
    }

    @Override public void onClick(View v) {
        perform(v.getId());
    }

    private boolean perform(int id) {
        if (id == R.id.change) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("holo", !holo).apply();
            recreate();
        } else if (id == R.id.dialog) {
            new AlertDialog.Builder(this).setTitle(themeName).setMessage(R.string.message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(android.R.string.ok, null).show();
        } else {
            return false;
        }
        return true;
    }
}
