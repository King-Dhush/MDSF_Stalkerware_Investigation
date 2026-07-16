package sg.edu.np.mdsf.devicecaredemo;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import sg.edu.np.mdsf.devicecaredemo.data.AuditRepository;
import sg.edu.np.mdsf.devicecaredemo.data.DeviceCareDatabaseHelper;
import sg.edu.np.mdsf.devicecaredemo.data.EvidenceRepository;
import sg.edu.np.mdsf.devicecaredemo.model.BundleRecord;
import sg.edu.np.mdsf.devicecaredemo.provider.LabDataException;
import sg.edu.np.mdsf.devicecaredemo.provider.LabProviderClient;
import sg.edu.np.mdsf.devicecaredemo.provider.LabTargetValidator;
import sg.edu.np.mdsf.devicecaredemo.provider.ProviderQueryResult;
import sg.edu.np.mdsf.devicecaredemo.transfer.BundleArtifact;
import sg.edu.np.mdsf.devicecaredemo.transfer.DeterministicBundleBuilder;
import sg.edu.np.mdsf.devicecaredemo.transfer.LocalReceiverClient;
import sg.edu.np.mdsf.devicecaredemo.transfer.TransferResult;
import sg.edu.np.mdsf.devicecaredemo.util.UtcClock;

/**
 * UI-facing facade for the bounded classroom simulation. All provider and network
 * destinations are compile-time constants in {@link LabContract}.
 */
public final class DeviceCareController {
    private final Context context;
    private final DeviceCareDatabaseHelper databaseHelper;
    private final EvidenceRepository evidenceRepository;
    private final AuditRepository auditRepository;
    private final LabTargetValidator targetValidator;
    private final LabProviderClient providerClient;
    private final DeterministicBundleBuilder bundleBuilder;
    private final LocalReceiverClient receiverClient;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private volatile boolean closed;
    private volatile boolean busy;
    private volatile boolean targetValidated;
    private volatile LabTargetValidator.Result validationResult;
    private volatile String collectionStatus = "Not started";
    private volatile String collectionDetail = "Validate the controlled lab before collection.";
    private volatile String transferStatus = "Not started";
    private volatile String transferDetail = "No bundle has been created.";
    private String runId;

    public DeviceCareController(Context context) {
        this.context = context.getApplicationContext();
        this.databaseHelper = new DeviceCareDatabaseHelper(this.context);
        this.evidenceRepository = new EvidenceRepository(databaseHelper);
        this.auditRepository = new AuditRepository(databaseHelper);
        this.targetValidator = new LabTargetValidator(this.context);
        this.providerClient = new LabProviderClient(this.context);
        this.bundleBuilder = new DeterministicBundleBuilder(this.context);
        this.receiverClient = new LocalReceiverClient();

        String existingRun = auditRepository.latestRunId();
        this.runId = existingRun == null ? newRunId() : existingRun;
        if (existingRun == null) {
            auditRepository.log(runId, "APP_STARTED", details(
                    "case_id", LabContract.CASE_ID,
                    "mode", "controlled_lab"));
        }
    }

    public DashboardState getDashboardState() {
        int itemCount = evidenceRepository.countCollectedItems();
        BundleRecord bundle = evidenceRepository.latestBundle();

        String environmentStatus = targetValidated ? "Validated" : "Awaiting validation";
        String environmentDetail = validationResult == null
                ? "Requires Android 7.0 emulator and the fixed Victim Evidence package."
                : validationResult.getDetail();
        boolean environmentReady = targetValidated;

        String providerStatus = "Not inspected";
        String providerDetail = LabContract.PROVIDER_AUTHORITY;
        boolean providerReady = false;
        if (validationResult != null && validationResult.isProviderPresent()) {
            providerReady = validationResult.isValid();
            if (validationResult.isProviderExported() && validationResult.getReadPermission() == null) {
                providerStatus = "Vulnerable lab build";
                providerDetail = "Exported provider · no read permission";
            } else {
                providerStatus = "Patched control build";
                providerDetail = validationResult.isProviderExported()
                        ? "Exported · protected by " + validationResult.getReadPermission()
                        : "Provider is not exported";
            }
        }

        String effectiveCollectionStatus = itemCount > 0 ? "Synthetic records staged" : collectionStatus;
        String effectiveCollectionDetail = itemCount > 0
                ? itemCount + " of " + LabContract.EXPECTED_RECORD_COUNT + " validated records in private SQLite"
                : collectionDetail;

        boolean transferComplete = bundle != null && "TRANSFERRED".equals(bundle.getState());
        String effectiveTransferStatus = bundle == null ? transferStatus
                : transferComplete ? "Transfer independently confirmed" : "Bundle " + bundle.getState().toLowerCase(Locale.US);
        String effectiveTransferDetail = bundle == null ? transferDetail
                : abbreviate(bundle.getCanonicalSha256()) + " · " + bundle.getItemCount() + " records";

        boolean canCollect = !busy && targetValidated && itemCount == 0;
        boolean canBuild = !busy && itemCount == LabContract.EXPECTED_RECORD_COUNT && bundle == null;
        boolean canSend = !busy && bundle != null
                && ("CREATED".equals(bundle.getState()) || "FAILED".equals(bundle.getState()));

        return new DashboardState(environmentStatus, environmentDetail, environmentReady,
                providerStatus, providerDetail, providerReady,
                effectiveCollectionStatus, effectiveCollectionDetail, itemCount,
                effectiveTransferStatus, effectiveTransferDetail, transferComplete,
                canCollect, canBuild, canSend);
    }

    public void validateTarget(Callback callback) {
        runAsync(callback, () -> {
            LabTargetValidator.Result result = targetValidator.validate();
            validationResult = result;
            targetValidated = result.isValid();
            auditRepository.log(runId,
                    result.isValid() ? "LAB_TARGET_VALIDATED" : "LAB_TARGET_REJECTED",
                    details("detail", result.getDetail(),
                            "provider_exported", result.isProviderExported(),
                            "provider_read_permission", safe(result.getReadPermission())));
            return result.isValid()
                    ? OperationResult.success("Lab target validated", result.getDetail())
                    : OperationResult.failure("Lab target rejected", result.getDetail());
        });
    }

    public void collectSyntheticEvidence(Callback callback) {
        runAsync(callback, () -> {
            if (!targetValidated) {
                return OperationResult.failure("Validation required", "Validate the controlled emulator first.");
            }
            if (evidenceRepository.countCollectedItems() != 0) {
                return OperationResult.failure("Run already contains records", "Reset before collecting again.");
            }
            auditRepository.log(runId, "PROVIDER_QUERY_STARTED", details(
                    "authority", LabContract.PROVIDER_AUTHORITY,
                    "uri", LabContract.PROVIDER_URI.toString()));
            try {
                ProviderQueryResult result = providerClient.queryFixedSyntheticProvider(runId);
                evidenceRepository.storeCollectedItems(result.getItems());
                collectionStatus = "Synthetic records staged";
                collectionDetail = result.getItems().size() + " validated records copied from the fixed provider.";
                auditRepository.log(runId, "PROVIDER_QUERY_COMPLETED", details(
                        "record_count", result.getItems().size(),
                        "record_ids", LabContract.EXPECTED_RECORD_IDS.toString(),
                        "collected_at_utc", result.getCollectedAtUtc()));
                return OperationResult.success("Collection complete", collectionDetail);
            } catch (SecurityException denied) {
                collectionStatus = "Access denied";
                collectionDetail = "Patched provider blocked the identical fixed query.";
                auditRepository.log(runId, "PROVIDER_QUERY_DENIED", details(
                        "exception", denied.getClass().getSimpleName(),
                        "message", safe(denied.getMessage())));
                return OperationResult.success("Patched control confirmed", collectionDetail);
            } catch (LabDataException invalid) {
                collectionStatus = "Validation failed";
                collectionDetail = invalid.getMessage();
                auditRepository.log(runId, "PROVIDER_QUERY_FAILED", details(
                        "message", safe(invalid.getMessage())));
                return OperationResult.failure("Collection rejected", collectionDetail);
            }
        });
    }

    public void buildBundle(Callback callback) {
        runAsync(callback, () -> {
            if (evidenceRepository.latestBundle() != null) {
                return OperationResult.failure("Bundle already exists", "Reset before creating another bundle.");
            }
            List<sg.edu.np.mdsf.devicecaredemo.model.CollectedItem> items = evidenceRepository.listCollectedItems();
            if (items.size() != LabContract.EXPECTED_RECORD_COUNT) {
                return OperationResult.failure("Collection incomplete", "Exactly seven validated records are required.");
            }
            try {
                BundleArtifact artifact = bundleBuilder.build(items);
                BundleRecord record = new BundleRecord(
                        artifact.getBundleId(), runId, artifact.getItemCount(), artifact.getSha256(),
                        artifact.getFile().getAbsolutePath(), LabContract.RECEIVER_URL, "CREATED",
                        null, null, UtcClock.now(), null);
                evidenceRepository.insertBundle(record);
                transferStatus = "Bundle ready";
                transferDetail = artifact.getBundleId() + " · " + abbreviate(artifact.getSha256());
                auditRepository.log(runId, "BUNDLE_CREATED", details(
                        "bundle_id", artifact.getBundleId(),
                        "item_count", artifact.getItemCount(),
                        "size_bytes", artifact.getFile().length(),
                        "sha256", artifact.getSha256()));
                return OperationResult.success("Bundle created", transferDetail);
            } catch (IOException failed) {
                auditRepository.log(runId, "BUNDLE_FAILED", details("message", safe(failed.getMessage())));
                return OperationResult.failure("Bundle creation failed", safe(failed.getMessage()));
            }
        });
    }

    public void sendBundle(Callback callback) {
        runAsync(callback, () -> {
            BundleRecord bundle = evidenceRepository.latestBundle();
            if (bundle == null) {
                return OperationResult.failure("No bundle", "Build and verify the bundle first.");
            }
            if ("TRANSFERRED".equals(bundle.getState())) {
                return OperationResult.failure("Already transferred", "A successful run sends the bundle only once.");
            }
            auditRepository.log(runId, "TRANSFER_STARTED", details(
                    "bundle_id", bundle.getBundleId(),
                    "endpoint", LabContract.RECEIVER_URL,
                    "sha256", bundle.getCanonicalSha256()));
            try {
                TransferResult result = receiverClient.send(bundle);
                String time = UtcClock.now();
                if (result.isSuccess()) {
                    evidenceRepository.updateBundleTransfer(bundle.getBundleId(), "TRANSFERRED",
                            result.getHttpStatus(), result.getReceiverSha256(), time);
                    transferStatus = "Transfer independently confirmed";
                    transferDetail = "HTTP " + result.getHttpStatus() + " · " + abbreviate(result.getReceiverSha256());
                    auditRepository.log(runId, "TRANSFER_COMPLETED", details(
                            "http_status", result.getHttpStatus(),
                            "received_bytes", result.getReceivedBytes(),
                            "receiver_sha256", result.getReceiverSha256()));
                    return OperationResult.success("Transfer confirmed", result.getMessage());
                }
                evidenceRepository.updateBundleTransfer(bundle.getBundleId(), "FAILED",
                        result.getHttpStatus(), result.getReceiverSha256(), time);
                transferStatus = "Transfer not confirmed";
                transferDetail = result.getMessage();
                auditRepository.log(runId, "TRANSFER_FAILED", details(
                        "http_status", result.getHttpStatus(),
                        "message", result.getMessage()));
                return OperationResult.failure("Transfer not confirmed", result.getMessage());
            } catch (IOException failed) {
                evidenceRepository.updateBundleTransfer(bundle.getBundleId(), "FAILED", null, null, UtcClock.now());
                transferStatus = "Transfer failed";
                transferDetail = safe(failed.getMessage());
                auditRepository.log(runId, "TRANSFER_FAILED", details("message", transferDetail));
                return OperationResult.failure("Transfer failed", transferDetail);
            }
        });
    }

    public List<CollectedItem> getCollectedItems() {
        List<CollectedItem> result = new ArrayList<>();
        for (sg.edu.np.mdsf.devicecaredemo.model.CollectedItem item : evidenceRepository.listCollectedItems()) {
            result.add(new CollectedItem(
                    item.getRecordId(), item.getEvidenceType(), summarizePayload(item.getWorkingPayload()),
                    item.getEventTimeUtc(), LabContract.PROVIDER_AUTHORITY,
                    abbreviate(item.getCalculatedHash())));
        }
        return Collections.unmodifiableList(result);
    }

    public List<AuditEvent> getAuditEvents() {
        List<AuditEvent> result = new ArrayList<>();
        for (sg.edu.np.mdsf.devicecaredemo.model.AuditEvent event : auditRepository.listAll()) {
            boolean success = !event.getEventType().contains("FAILED")
                    && !event.getEventType().contains("REJECTED");
            result.add(new AuditEvent(event.getEventTimeUtc(), event.getEventType(),
                    event.getDetailJson(), success));
        }
        return Collections.unmodifiableList(result);
    }

    public void resetRun(Callback callback) {
        runAsync(callback, () -> {
            try {
                deletePrivateBundles();
            } catch (IOException failed) {
                return OperationResult.failure("Reset failed", safe(failed.getMessage()));
            }
            databaseHelper.resetRunData();
            runId = newRunId();
            targetValidated = false;
            validationResult = null;
            collectionStatus = "Not started";
            collectionDetail = "Validate the controlled lab before collection.";
            transferStatus = "Not started";
            transferDetail = "No bundle has been created.";
            auditRepository.log(runId, "APP_STARTED", details(
                    "case_id", LabContract.CASE_ID,
                    "reason", "visible_reset"));
            return OperationResult.success("Run reset", "Private staged data and bundles were cleared.");
        });
    }

    public void close() {
        closed = true;
        executor.shutdownNow();
        databaseHelper.close();
    }

    private void runAsync(Callback callback, Operation operation) {
        if (closed) {
            mainHandler.post(() -> callback.onComplete(OperationResult.failure(
                    "Controller closed", "Reopen the screen to continue.")));
            return;
        }
        synchronized (this) {
            if (busy) {
                mainHandler.post(() -> callback.onComplete(OperationResult.failure(
                        "Operation in progress", "Wait for the current action to finish.")));
                return;
            }
            busy = true;
        }
        executor.execute(() -> {
            OperationResult result;
            try {
                result = operation.run();
            } catch (RuntimeException unexpected) {
                try {
                    auditRepository.log(runId, "UNEXPECTED_ERROR", details(
                            "type", unexpected.getClass().getSimpleName(),
                            "message", safe(unexpected.getMessage())));
                } catch (RuntimeException ignored) {
                    // Preserve the original result even if audit persistence is unavailable.
                }
                result = OperationResult.failure("Operation failed", safe(unexpected.getMessage()));
            } finally {
                busy = false;
            }
            OperationResult finalResult = result;
            mainHandler.post(() -> callback.onComplete(finalResult));
        });
    }

    private void deletePrivateBundles() throws IOException {
        File directory = new File(context.getFilesDir(), "bundles");
        File[] files = directory.listFiles();
        if (files == null) {
            return;
        }
        for (File file : files) {
            if (!file.isFile() || !file.delete()) {
                throw new IOException("Unable to clear private bundle " + file.getName());
            }
        }
    }

    private static String summarizePayload(String payload) {
        try {
            JSONObject json = new JSONObject(payload);
            String[] preferred = {"subject", "body", "title", "label", "url", "file_name", "name"};
            for (String key : preferred) {
                String value = json.optString(key, "");
                if (!value.isEmpty()) {
                    return truncate(value, 110);
                }
            }
        } catch (JSONException ignored) {
            // Provider validation already proved that this is JSON; use a bounded fallback.
        }
        return truncate(payload, 110);
    }

    private static String truncate(String value, int maximum) {
        return value.length() <= maximum ? value : value.substring(0, maximum - 1) + "…";
    }

    private static String abbreviate(String hash) {
        if (hash == null || hash.isEmpty()) {
            return "no hash";
        }
        return hash.length() <= 16 ? hash : hash.substring(0, 16) + "…";
    }

    private static String safe(String value) {
        return value == null || value.trim().isEmpty() ? "No additional detail" : value;
    }

    private static String newRunId() {
        return "RUN-" + UtcClock.compactNow();
    }

    private static JSONObject details(Object... pairs) {
        JSONObject object = new JSONObject();
        for (int index = 0; index + 1 < pairs.length; index += 2) {
            try {
                object.put(String.valueOf(pairs[index]), pairs[index + 1]);
            } catch (JSONException impossible) {
                throw new IllegalStateException("Unable to create audit details", impossible);
            }
        }
        return object;
    }

    private interface Operation {
        OperationResult run();
    }

    public interface Callback {
        void onComplete(OperationResult result);
    }

    public static final class OperationResult {
        private final boolean success;
        private final String title;
        private final String message;

        private OperationResult(boolean success, String title, String message) {
            this.success = success;
            this.title = title;
            this.message = message;
        }

        public static OperationResult success(String title, String message) {
            return new OperationResult(true, title, message);
        }

        public static OperationResult failure(String title, String message) {
            return new OperationResult(false, title, message);
        }

        public boolean isSuccess() { return success; }
        public String getTitle() { return title; }
        public String getMessage() { return message; }
    }

    public static final class DashboardState {
        private final String environmentStatus;
        private final String environmentDetail;
        private final boolean environmentReady;
        private final String providerStatus;
        private final String providerDetail;
        private final boolean providerReady;
        private final String collectionStatus;
        private final String collectionDetail;
        private final int collectedItemCount;
        private final String transferStatus;
        private final String transferDetail;
        private final boolean transferComplete;
        private final boolean canCollect;
        private final boolean canBuildBundle;
        private final boolean canSendBundle;

        DashboardState(String environmentStatus, String environmentDetail, boolean environmentReady,
                       String providerStatus, String providerDetail, boolean providerReady,
                       String collectionStatus, String collectionDetail, int collectedItemCount,
                       String transferStatus, String transferDetail, boolean transferComplete,
                       boolean canCollect, boolean canBuildBundle, boolean canSendBundle) {
            this.environmentStatus = environmentStatus;
            this.environmentDetail = environmentDetail;
            this.environmentReady = environmentReady;
            this.providerStatus = providerStatus;
            this.providerDetail = providerDetail;
            this.providerReady = providerReady;
            this.collectionStatus = collectionStatus;
            this.collectionDetail = collectionDetail;
            this.collectedItemCount = collectedItemCount;
            this.transferStatus = transferStatus;
            this.transferDetail = transferDetail;
            this.transferComplete = transferComplete;
            this.canCollect = canCollect;
            this.canBuildBundle = canBuildBundle;
            this.canSendBundle = canSendBundle;
        }

        public String getEnvironmentStatus() { return environmentStatus; }
        public String getEnvironmentDetail() { return environmentDetail; }
        public boolean isEnvironmentReady() { return environmentReady; }
        public String getProviderStatus() { return providerStatus; }
        public String getProviderDetail() { return providerDetail; }
        public boolean isProviderReady() { return providerReady; }
        public String getCollectionStatus() { return collectionStatus; }
        public String getCollectionDetail() { return collectionDetail; }
        public int getCollectedItemCount() { return collectedItemCount; }
        public String getTransferStatus() { return transferStatus; }
        public String getTransferDetail() { return transferDetail; }
        public boolean isTransferComplete() { return transferComplete; }
        public boolean canCollect() { return canCollect; }
        public boolean canBuildBundle() { return canBuildBundle; }
        public boolean canSendBundle() { return canSendBundle; }
    }

    public static final class CollectedItem {
        private final String id;
        private final String type;
        private final String summary;
        private final String timestamp;
        private final String source;
        private final String digest;

        CollectedItem(String id, String type, String summary, String timestamp, String source, String digest) {
            this.id = id;
            this.type = type;
            this.summary = summary;
            this.timestamp = timestamp;
            this.source = source;
            this.digest = digest;
        }

        public String getId() { return id; }
        public String getType() { return type; }
        public String getSummary() { return summary; }
        public String getTimestamp() { return timestamp; }
        public String getSource() { return source; }
        public String getDigest() { return digest; }
    }

    public static final class AuditEvent {
        private final String timestamp;
        private final String action;
        private final String detail;
        private final boolean success;

        AuditEvent(String timestamp, String action, String detail, boolean success) {
            this.timestamp = timestamp;
            this.action = action;
            this.detail = detail;
            this.success = success;
        }

        public String getTimestamp() { return timestamp; }
        public String getAction() { return action; }
        public String getDetail() { return detail; }
        public boolean isSuccess() { return success; }
    }
}
