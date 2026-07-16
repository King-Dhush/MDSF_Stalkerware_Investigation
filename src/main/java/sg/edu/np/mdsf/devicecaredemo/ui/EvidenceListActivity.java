package sg.edu.np.mdsf.devicecaredemo.ui;

import android.app.Activity;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.ListView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import sg.edu.np.mdsf.devicecaredemo.DeviceCareController;
import sg.edu.np.mdsf.devicecaredemo.R;

/** Displays the controller's presentation models without querying any data source directly. */
public final class EvidenceListActivity extends Activity {
    private DeviceCareController controller;
    private EvidenceAdapter adapter;
    private TextView countBadge;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_evidence_list);
        getWindow().setStatusBarColor(getColor(R.color.navy_950));
        getWindow().setNavigationBarColor(getColor(R.color.navy_950));

        controller = new DeviceCareController(this);
        ImageButton backButton = findViewById(R.id.back_button);
        countBadge = findViewById(R.id.record_count_badge);
        ListView listView = findViewById(R.id.evidence_list);
        View emptyView = findViewById(R.id.empty_view);

        adapter = new EvidenceAdapter(this, new ArrayList<>());
        listView.setAdapter(adapter);
        listView.setEmptyView(emptyView);
        backButton.setOnClickListener(view -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadRecords();
    }

    @Override
    protected void onDestroy() {
        if (controller != null) {
            controller.close();
            controller = null;
        }
        super.onDestroy();
    }

    private void loadRecords() {
        List<DeviceCareController.CollectedItem> records = controller == null
                ? Collections.emptyList()
                : controller.getCollectedItems();
        List<DeviceCareController.CollectedItem> snapshot = records == null
                ? Collections.emptyList()
                : new ArrayList<>(records);

        adapter.replaceWith(snapshot);
        countBadge.setText(getString(R.string.records_count, snapshot.size()));
    }

    private static final class EvidenceAdapter
            extends ArrayAdapter<DeviceCareController.CollectedItem> {
        private final LayoutInflater inflater;

        EvidenceAdapter(Activity activity, List<DeviceCareController.CollectedItem> items) {
            super(activity, 0, items);
            inflater = activity.getLayoutInflater();
        }

        void replaceWith(List<DeviceCareController.CollectedItem> items) {
            clear();
            addAll(items);
            notifyDataSetChanged();
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            ViewHolder holder;
            if (row == null) {
                row = inflater.inflate(R.layout.item_evidence, parent, false);
                holder = new ViewHolder(row);
                row.setTag(holder);
            } else {
                holder = (ViewHolder) row.getTag();
            }

            DeviceCareController.CollectedItem item = getItem(position);
            if (item != null) {
                holder.type.setText(valueOrFallback(item.getType()));
                holder.timestamp.setText(valueOrFallback(item.getTimestamp()));
                holder.summary.setText(valueOrFallback(item.getSummary()));
                holder.id.setText(getContext().getString(
                        R.string.record_id, valueOrFallback(item.getId())));
                holder.source.setText(getContext().getString(
                        R.string.record_source, valueOrFallback(item.getSource())));
                holder.digest.setText(getContext().getString(
                        R.string.record_digest, valueOrFallback(item.getDigest())));
            }
            return row;
        }

        @Override
        public boolean isEnabled(int position) {
            return false;
        }

        private String valueOrFallback(String value) {
            return value == null || value.trim().isEmpty()
                    ? getContext().getString(R.string.value_unavailable)
                    : value;
        }
    }

    private static final class ViewHolder {
        final TextView type;
        final TextView timestamp;
        final TextView summary;
        final TextView id;
        final TextView source;
        final TextView digest;

        ViewHolder(View row) {
            type = row.findViewById(R.id.record_type);
            timestamp = row.findViewById(R.id.record_timestamp);
            summary = row.findViewById(R.id.record_summary);
            id = row.findViewById(R.id.record_id);
            source = row.findViewById(R.id.record_source);
            digest = row.findViewById(R.id.record_digest);
        }
    }
}
