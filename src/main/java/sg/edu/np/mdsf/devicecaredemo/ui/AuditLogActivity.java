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

/** Displays the controller's audit presentation models as a chronological timeline. */
public final class AuditLogActivity extends Activity {
    private DeviceCareController controller;
    private AuditAdapter adapter;
    private TextView countBadge;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_audit_log);
        getWindow().setStatusBarColor(getColor(R.color.navy_950));
        getWindow().setNavigationBarColor(getColor(R.color.navy_950));

        controller = new DeviceCareController(this);
        ImageButton backButton = findViewById(R.id.back_button);
        countBadge = findViewById(R.id.audit_count_badge);
        ListView listView = findViewById(R.id.audit_list);
        View emptyView = findViewById(R.id.empty_view);

        adapter = new AuditAdapter(this, new ArrayList<>());
        listView.setAdapter(adapter);
        listView.setEmptyView(emptyView);
        backButton.setOnClickListener(view -> finish());
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadEvents();
    }

    @Override
    protected void onDestroy() {
        if (controller != null) {
            controller.close();
            controller = null;
        }
        super.onDestroy();
    }

    private void loadEvents() {
        List<DeviceCareController.AuditEvent> events = controller == null
                ? Collections.emptyList()
                : controller.getAuditEvents();
        List<DeviceCareController.AuditEvent> snapshot = events == null
                ? Collections.emptyList()
                : new ArrayList<>(events);

        adapter.replaceWith(snapshot);
        countBadge.setText(getString(R.string.audit_count, snapshot.size()));
    }

    private static final class AuditAdapter extends ArrayAdapter<DeviceCareController.AuditEvent> {
        private final LayoutInflater inflater;

        AuditAdapter(Activity activity, List<DeviceCareController.AuditEvent> items) {
            super(activity, 0, items);
            inflater = activity.getLayoutInflater();
        }

        void replaceWith(List<DeviceCareController.AuditEvent> items) {
            clear();
            addAll(items);
            notifyDataSetChanged();
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            View row = convertView;
            ViewHolder holder;
            if (row == null) {
                row = inflater.inflate(R.layout.item_audit_event, parent, false);
                holder = new ViewHolder(row);
                row.setTag(holder);
            } else {
                holder = (ViewHolder) row.getTag();
            }

            DeviceCareController.AuditEvent event = getItem(position);
            if (event != null) {
                boolean success = event.isSuccess();
                holder.action.setText(valueOrFallback(event.getAction()));
                holder.detail.setText(valueOrFallback(event.getDetail()));
                holder.timestamp.setText(valueOrFallback(event.getTimestamp()));
                holder.outcome.setText(success
                        ? R.string.audit_success
                        : R.string.audit_not_success);
                holder.outcome.setBackgroundResource(success
                        ? R.drawable.bg_badge_green
                        : R.drawable.bg_badge_amber);
                holder.outcome.setTextColor(getContext().getColor(success
                        ? R.color.success_700
                        : R.color.warning_800));
                holder.dot.setBackgroundResource(success
                        ? R.drawable.bg_timeline_success
                        : R.drawable.bg_timeline_attention);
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
        final View dot;
        final TextView action;
        final TextView outcome;
        final TextView detail;
        final TextView timestamp;

        ViewHolder(View row) {
            dot = row.findViewById(R.id.audit_dot);
            action = row.findViewById(R.id.audit_action);
            outcome = row.findViewById(R.id.audit_outcome);
            detail = row.findViewById(R.id.audit_detail);
            timestamp = row.findViewById(R.id.audit_timestamp);
        }
    }
}
