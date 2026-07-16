package sg.edu.np.mdsf.devicecaredemo;

import android.net.Uri;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class LabContract {
    public static final String CASE_ID = "MDSF-2026-SARA";
    public static final String VICTIM_PACKAGE = "sg.edu.np.mdsf.victimevidence";
    public static final String PROVIDER_AUTHORITY = "sg.edu.np.mdsf.victimevidence.provider";
    public static final Uri PROVIDER_URI = Uri.parse(
            "content://sg.edu.np.mdsf.victimevidence.provider/evidence");
    public static final String RECEIVER_URL = "http://10.0.2.2:8765/upload";
    public static final String RECEIVER_HEALTH_URL = "http://10.0.2.2:8765/health";
    public static final String DEVICE_LABEL = "Sara_Pixel_API24";
    public static final String OPERATOR_ALIAS = "MARK-LAB";
    public static final String BUNDLE_SCHEMA = "mdsf-lab-bundle-v2";
    public static final String SCENARIO_COLLECTION_TIME_UTC = "2026-08-04T01:00:00Z";

    public static final int EXPECTED_RECORD_COUNT = 7;
    public static final int MAX_RECORD_BYTES = 64 * 1024;
    public static final int MAX_RESPONSE_BYTES = 64 * 1024;
    public static final int MAX_BUNDLE_BYTES = 1024 * 1024;

    public static final String[] PROVIDER_PROJECTION = {
            "record_id",
            "evidence_type",
            "event_time_utc",
            "payload_json",
            "payload_sha256"
    };

    public static final Set<String> EXPECTED_RECORD_IDS = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(
                    "MSG-002",
                    "EML-001",
                    "WEB-001",
                    "LOC-001",
                    "IMG-001",
                    "NOTE-001",
                    "DL-001"
            ))
    );

    private LabContract() {
    }
}
