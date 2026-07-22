package sg.edu.np.mdsf.devicecaredemo.data;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import sg.edu.np.mdsf.devicecaredemo.model.AuditEvent;
import sg.edu.np.mdsf.devicecaredemo.util.Sha256;
import sg.edu.np.mdsf.devicecaredemo.util.UtcClock;

public final class AuditRepository {
    private final DeviceCareDatabaseHelper helper;

    public AuditRepository(DeviceCareDatabaseHelper helper) {
        this.helper = helper;
    }

    public synchronized AuditEvent log(String runId, String eventType, JSONObject details) {
        SQLiteDatabase database = helper.getWritableDatabase();
        String previousHash = latestHash(database, runId);
        String time = UtcClock.now();
        String detailJson = details == null ? "{}" : details.toString();
        String canonical = runId + "\n" + eventType + "\n" + time + "\n" +
                detailJson + "\n" + (previousHash == null ? "" : previousHash);
        String eventHash = Sha256.ofUtf8(canonical);

        ContentValues values = new ContentValues();
        values.put("run_id", runId);
        values.put("event_type", eventType);
        values.put("event_time_utc", time);
        values.put("detail_json", detailJson);
        values.put("previous_hash", previousHash);
        values.put("event_hash", eventHash);
        long sequence = database.insertOrThrow("audit_events", null, values);
        return new AuditEvent(sequence, runId, eventType, time, detailJson, previousHash, eventHash);
    }

    public List<AuditEvent> listAll() {
        List<AuditEvent> events = new ArrayList<>();
        SQLiteDatabase database = helper.getReadableDatabase();
        try (Cursor cursor = database.query(
                "audit_events",
                new String[]{"sequence_no", "run_id", "event_type", "event_time_utc",
                        "detail_json", "previous_hash", "event_hash"},
                null, null, null, null, "sequence_no ASC")) {
            while (cursor.moveToNext()) {
                events.add(new AuditEvent(
                        cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                        cursor.getString(3), cursor.getString(4), cursor.getString(5),
                        cursor.getString(6)));
            }
        }
        return events;
    }

    public String latestRunId() {
        SQLiteDatabase database = helper.getReadableDatabase();
        try (Cursor cursor = database.query(
                "audit_events", new String[]{"run_id"}, null, null, null, null,
                "sequence_no DESC", "1")) {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        }
    }

    private static String latestHash(SQLiteDatabase database, String runId) {
        try (Cursor cursor = database.query(
                "audit_events", new String[]{"event_hash"}, "run_id = ?",
                new String[]{runId}, null, null, "sequence_no DESC", "1")) {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        }
    }
}
