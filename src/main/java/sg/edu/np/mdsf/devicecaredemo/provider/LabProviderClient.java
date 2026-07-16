package sg.edu.np.mdsf.devicecaredemo.provider;

import android.content.Context;
import android.database.Cursor;

import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import sg.edu.np.mdsf.devicecaredemo.LabContract;
import sg.edu.np.mdsf.devicecaredemo.model.CollectedItem;
import sg.edu.np.mdsf.devicecaredemo.util.Sha256;
import sg.edu.np.mdsf.devicecaredemo.util.UtcClock;

public final class LabProviderClient {
    private static final Pattern UTC_PATTERN = Pattern.compile(
            "^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}(?:\\.\\d{1,3})?Z$");
    private static final Pattern SHA256_PATTERN = Pattern.compile("^[0-9a-f]{64}$");

    private final Context context;

    public LabProviderClient(Context context) {
        this.context = context.getApplicationContext();
    }

    public ProviderQueryResult queryFixedSyntheticProvider(String runId) throws LabDataException {
        String collectedAt = UtcClock.now();
        List<CollectedItem> items = new ArrayList<>();
        Set<String> seenIds = new HashSet<>();

        try (Cursor cursor = context.getContentResolver().query(
                LabContract.PROVIDER_URI,
                LabContract.PROVIDER_PROJECTION,
                null,
                null,
                null)) {
            if (cursor == null) {
                throw new LabDataException("The laboratory provider returned no cursor");
            }
            requireExactColumns(cursor);
            if (cursor.getCount() > LabContract.EXPECTED_RECORD_COUNT) {
                throw new LabDataException("The provider returned more than seven records");
            }

            int idIndex = cursor.getColumnIndexOrThrow("record_id");
            int typeIndex = cursor.getColumnIndexOrThrow("evidence_type");
            int timeIndex = cursor.getColumnIndexOrThrow("event_time_utc");
            int payloadIndex = cursor.getColumnIndexOrThrow("payload_json");
            int hashIndex = cursor.getColumnIndexOrThrow("payload_sha256");

            while (cursor.moveToNext()) {
                String id = required(cursor.getString(idIndex), "record_id");
                String type = required(cursor.getString(typeIndex), "evidence_type");
                String eventTime = required(cursor.getString(timeIndex), "event_time_utc");
                String payload = required(cursor.getString(payloadIndex), "payload_json");
                String providerHash = required(cursor.getString(hashIndex), "payload_sha256").toLowerCase();

                if (!LabContract.EXPECTED_RECORD_IDS.contains(id)) {
                    throw new LabDataException("Unexpected synthetic record ID: " + id);
                }
                if (!seenIds.add(id)) {
                    throw new LabDataException("Duplicate synthetic record ID: " + id);
                }
                if (!UTC_PATTERN.matcher(eventTime).matches()) {
                    throw new LabDataException("Invalid UTC timestamp for " + id);
                }
                if (payload.getBytes(StandardCharsets.UTF_8).length > LabContract.MAX_RECORD_BYTES) {
                    throw new LabDataException("Synthetic payload exceeds size limit for " + id);
                }
                validateJsonObject(payload, id);
                if (!SHA256_PATTERN.matcher(providerHash).matches()) {
                    throw new LabDataException("Invalid provider hash for " + id);
                }
                String calculatedHash = Sha256.ofUtf8(payload);
                if (!calculatedHash.equals(providerHash)) {
                    throw new LabDataException("Hash mismatch for " + id);
                }

                items.add(new CollectedItem(id, type, eventTime, payload, payload,
                        providerHash, calculatedHash, collectedAt, runId));
            }
        } catch (SecurityException denied) {
            throw denied;
        } catch (LabDataException known) {
            throw known;
        } catch (RuntimeException unexpected) {
            throw new LabDataException("The fixed laboratory query failed validation", unexpected);
        }

        if (!seenIds.equals(LabContract.EXPECTED_RECORD_IDS)) {
            Set<String> missing = new HashSet<>(LabContract.EXPECTED_RECORD_IDS);
            missing.removeAll(seenIds);
            throw new LabDataException("Provider result is incomplete; missing " + missing);
        }
        return new ProviderQueryResult(items, collectedAt);
    }

    private static void requireExactColumns(Cursor cursor) throws LabDataException {
        String[] names = cursor.getColumnNames();
        if (names.length != LabContract.PROVIDER_PROJECTION.length) {
            throw new LabDataException("Unexpected provider projection width");
        }
        for (String required : LabContract.PROVIDER_PROJECTION) {
            if (cursor.getColumnIndex(required) < 0) {
                throw new LabDataException("Missing provider column: " + required);
            }
        }
    }

    private static String required(String value, String field) throws LabDataException {
        if (value == null || value.trim().isEmpty()) {
            throw new LabDataException("Missing required field: " + field);
        }
        return value;
    }

    private static void validateJsonObject(String payload, String id) throws LabDataException {
        try {
            new JSONObject(payload);
        } catch (JSONException invalid) {
            throw new LabDataException("Payload is not a JSON object for " + id, invalid);
        }
    }
}
