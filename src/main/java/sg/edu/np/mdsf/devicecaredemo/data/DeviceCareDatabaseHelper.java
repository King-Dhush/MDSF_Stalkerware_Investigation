package sg.edu.np.mdsf.devicecaredemo.data;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import sg.edu.np.mdsf.devicecaredemo.LabContract;

public final class DeviceCareDatabaseHelper extends SQLiteOpenHelper {
    public static final String DATABASE_NAME = "devicecare_lab.db";
    private static final int DATABASE_VERSION = 1;

    public DeviceCareDatabaseHelper(Context context) {
        super(context.getApplicationContext(), DATABASE_NAME, null, DATABASE_VERSION);
        setWriteAheadLoggingEnabled(true);
    }

    @Override
    public void onConfigure(SQLiteDatabase database) {
        super.onConfigure(database);
        database.setForeignKeyConstraintsEnabled(true);
    }

    @Override
    public void onCreate(SQLiteDatabase database) {
        database.execSQL("CREATE TABLE collected_items (" +
                "record_id TEXT PRIMARY KEY," +
                "evidence_type TEXT NOT NULL," +
                "event_time_utc TEXT NOT NULL," +
                "original_payload TEXT NOT NULL," +
                "working_payload TEXT NOT NULL," +
                "provider_hash TEXT NOT NULL," +
                "calculated_hash TEXT NOT NULL," +
                "collected_at_utc TEXT NOT NULL," +
                "run_id TEXT NOT NULL)");

        database.execSQL("CREATE TABLE bundles (" +
                "bundle_id TEXT PRIMARY KEY," +
                "run_id TEXT NOT NULL," +
                "item_count INTEGER NOT NULL," +
                "canonical_sha256 TEXT NOT NULL," +
                "local_path TEXT NOT NULL," +
                "endpoint TEXT NOT NULL," +
                "state TEXT NOT NULL," +
                "http_status INTEGER," +
                "receiver_sha256 TEXT," +
                "created_at_utc TEXT NOT NULL," +
                "transferred_at_utc TEXT)");

        database.execSQL("CREATE TABLE audit_events (" +
                "sequence_no INTEGER PRIMARY KEY AUTOINCREMENT," +
                "run_id TEXT NOT NULL," +
                "event_type TEXT NOT NULL," +
                "event_time_utc TEXT NOT NULL," +
                "detail_json TEXT NOT NULL," +
                "previous_hash TEXT," +
                "event_hash TEXT NOT NULL)");

        database.execSQL("CREATE TABLE app_config (" +
                "config_key TEXT PRIMARY KEY," +
                "config_value TEXT NOT NULL)");

        putConfig(database, "case_id", LabContract.CASE_ID);
        putConfig(database, "victim_package", LabContract.VICTIM_PACKAGE);
        putConfig(database, "provider_authority", LabContract.PROVIDER_AUTHORITY);
        putConfig(database, "provider_uri", LabContract.PROVIDER_URI.toString());
        putConfig(database, "receiver_url", LabContract.RECEIVER_URL);
        putConfig(database, "operator_alias", LabContract.OPERATOR_ALIAS);
        putConfig(database, "bundle_schema", LabContract.BUNDLE_SCHEMA);
    }

    @Override
    public void onUpgrade(SQLiteDatabase database, int oldVersion, int newVersion) {
        throw new IllegalStateException("No database migration is defined for this lab build");
    }

    public void resetRunData() {
        SQLiteDatabase database = getWritableDatabase();
        database.beginTransaction();
        try {
            database.delete("bundles", null, null);
            database.delete("collected_items", null, null);
            database.delete("audit_events", null, null);
            database.setTransactionSuccessful();
        } finally {
            database.endTransaction();
        }
    }

    private static void putConfig(SQLiteDatabase database, String key, String value) {
        ContentValues values = new ContentValues();
        values.put("config_key", key);
        values.put("config_value", value);
        database.insertOrThrow("app_config", null, values);
    }
}
