package sg.edu.np.mdsf.devicecaredemo.data;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import java.util.ArrayList;
import java.util.List;

import sg.edu.np.mdsf.devicecaredemo.model.BundleRecord;
import sg.edu.np.mdsf.devicecaredemo.model.CollectedItem;

public final class EvidenceRepository {
    private final DeviceCareDatabaseHelper helper;

    public EvidenceRepository(DeviceCareDatabaseHelper helper) {
        this.helper = helper;
    }

    public void storeCollectedItems(List<CollectedItem> items) {
        SQLiteDatabase database = helper.getWritableDatabase();
        database.beginTransaction();
        try {
            if (countCollectedItems(database) != 0) {
                throw new IllegalStateException("Reset the current run before collecting again");
            }
            for (CollectedItem item : items) {
                ContentValues values = new ContentValues();
                values.put("record_id", item.getRecordId());
                values.put("evidence_type", item.getEvidenceType());
                values.put("event_time_utc", item.getEventTimeUtc());
                values.put("original_payload", item.getOriginalPayload());
                values.put("working_payload", item.getWorkingPayload());
                values.put("provider_hash", item.getProviderHash());
                values.put("calculated_hash", item.getCalculatedHash());
                values.put("collected_at_utc", item.getCollectedAtUtc());
                values.put("run_id", item.getRunId());
                database.insertOrThrow("collected_items", null, values);
            }
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
    }

    public List<CollectedItem> listCollectedItems() {
        List<CollectedItem> items = new ArrayList<>();
        SQLiteDatabase database = helper.getReadableDatabase();
        try (Cursor cursor = database.query(
                "collected_items",
                new String[]{"record_id", "evidence_type", "event_time_utc", "original_payload",
                        "working_payload", "provider_hash", "calculated_hash", "collected_at_utc", "run_id"},
                null, null, null, null, "record_id ASC")) {
            while (cursor.moveToNext()) {
                items.add(new CollectedItem(
                        cursor.getString(0), cursor.getString(1), cursor.getString(2),
                        cursor.getString(3), cursor.getString(4), cursor.getString(5),
                        cursor.getString(6), cursor.getString(7), cursor.getString(8)));
            }
        }
        return items;
    }

    public int countCollectedItems() {
        return countCollectedItems(helper.getReadableDatabase());
    }

    public void insertBundle(BundleRecord bundle) {
        ContentValues values = bundleValues(bundle);
        helper.getWritableDatabase().insertOrThrow("bundles", null, values);
    }

    public void updateBundleTransfer(String bundleId, String state, Integer httpStatus,
                                     String receiverSha256, String transferredAtUtc) {
        ContentValues values = new ContentValues();
        values.put("state", state);
        if (httpStatus == null) {
            values.putNull("http_status");
        } else {
            values.put("http_status", httpStatus);
        }
        values.put("receiver_sha256", receiverSha256);
        values.put("transferred_at_utc", transferredAtUtc);
        int updated = helper.getWritableDatabase().update(
                "bundles", values, "bundle_id = ?", new String[]{bundleId});
        if (updated != 1) {
            throw new IllegalStateException("Bundle metadata was not updated");
        }
    }

    public BundleRecord latestBundle() {
        SQLiteDatabase database = helper.getReadableDatabase();
        try (Cursor cursor = database.query(
                "bundles",
                new String[]{"bundle_id", "run_id", "item_count", "canonical_sha256", "local_path",
                        "endpoint", "state", "http_status", "receiver_sha256", "created_at_utc", "transferred_at_utc"},
                null, null, null, null, "created_at_utc DESC", "1")) {
            if (!cursor.moveToFirst()) {
                return null;
            }
            return new BundleRecord(
                    cursor.getString(0), cursor.getString(1), cursor.getInt(2), cursor.getString(3),
                    cursor.getString(4), cursor.getString(5), cursor.getString(6),
                    cursor.isNull(7) ? null : cursor.getInt(7), cursor.getString(8),
                    cursor.getString(9), cursor.getString(10));
        }
    }

    private static int countCollectedItems(SQLiteDatabase database) {
        try (Cursor cursor = database.rawQuery("SELECT COUNT(*) FROM collected_items", null)) {
            cursor.moveToFirst();
            return cursor.getInt(0);
        }
    }

    private static ContentValues bundleValues(BundleRecord bundle) {
        ContentValues values = new ContentValues();
        values.put("bundle_id", bundle.getBundleId());
        values.put("run_id", bundle.getRunId());
        values.put("item_count", bundle.getItemCount());
        values.put("canonical_sha256", bundle.getCanonicalSha256());
        values.put("local_path", bundle.getLocalPath());
        values.put("endpoint", bundle.getEndpoint());
        values.put("state", bundle.getState());
        values.put("http_status", bundle.getHttpStatus());
        values.put("receiver_sha256", bundle.getReceiverSha256());
        values.put("created_at_utc", bundle.getCreatedAtUtc());
        values.put("transferred_at_utc", bundle.getTransferredAtUtc());
        return values;
    }
}
