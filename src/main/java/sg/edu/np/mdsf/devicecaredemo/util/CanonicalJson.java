package sg.edu.np.mdsf.devicecaredemo.util;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import sg.edu.np.mdsf.devicecaredemo.LabContract;
import sg.edu.np.mdsf.devicecaredemo.model.CollectedItem;

public final class CanonicalJson {
    private CanonicalJson() {
    }

    public static String buildBundle(String bundleId, String runId, List<CollectedItem> sourceItems) {
        List<CollectedItem> items = new ArrayList<>(sourceItems);
        Collections.sort(items, Comparator.comparing(CollectedItem::getRecordId));

        StringBuilder json = new StringBuilder(8192);
        json.append('{');
        field(json, "schema", LabContract.BUNDLE_SCHEMA).append(',');
        field(json, "case_id", LabContract.CASE_ID).append(',');
        field(json, "bundle_id", bundleId).append(',');
        field(json, "run_id", runId).append(',');
        field(json, "device_label", LabContract.DEVICE_LABEL).append(',');
        field(json, "source_package", LabContract.VICTIM_PACKAGE).append(',');
        field(json, "source_provider", LabContract.PROVIDER_AUTHORITY).append(',');
        field(json, "source_uri", LabContract.PROVIDER_URI.toString()).append(',');
        field(json, "scenario_collection_time_utc", LabContract.SCENARIO_COLLECTION_TIME_UTC).append(',');
        json.append(JSONObject.quote("item_count")).append(':').append(items.size()).append(',');
        json.append(JSONObject.quote("records")).append(':').append('[');

        for (int index = 0; index < items.size(); index++) {
            if (index > 0) {
                json.append(',');
            }
            CollectedItem item = items.get(index);
            json.append('{');
            field(json, "record_id", item.getRecordId()).append(',');
            field(json, "evidence_type", item.getEvidenceType()).append(',');
            field(json, "event_time_utc", item.getEventTimeUtc()).append(',');
            field(json, "original_payload_json", item.getOriginalPayload()).append(',');
            field(json, "working_payload_json", item.getWorkingPayload()).append(',');
            field(json, "provider_sha256", item.getProviderHash()).append(',');
            field(json, "calculated_sha256", item.getCalculatedHash());
            json.append('}');
        }

        json.append(']').append('}').append('\n');
        return json.toString();
    }

    private static StringBuilder field(StringBuilder json, String key, String value) {
        return json.append(JSONObject.quote(key)).append(':').append(JSONObject.quote(value));
    }
}
