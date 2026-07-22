package sg.edu.np.mdsf.devicecaredemo.model;

public final class BundleRecord {
    private final String bundleId;
    private final String runId;
    private final int itemCount;
    private final String canonicalSha256;
    private final String localPath;
    private final String endpoint;
    private final String state;
    private final Integer httpStatus;
    private final String receiverSha256;
    private final String createdAtUtc;
    private final String transferredAtUtc;

    public BundleRecord(String bundleId, String runId, int itemCount, String canonicalSha256,
                        String localPath, String endpoint, String state, Integer httpStatus,
                        String receiverSha256, String createdAtUtc, String transferredAtUtc) {
        this.bundleId = bundleId;
        this.runId = runId;
        this.itemCount = itemCount;
        this.canonicalSha256 = canonicalSha256;
        this.localPath = localPath;
        this.endpoint = endpoint;
        this.state = state;
        this.httpStatus = httpStatus;
        this.receiverSha256 = receiverSha256;
        this.createdAtUtc = createdAtUtc;
        this.transferredAtUtc = transferredAtUtc;
    }

    public String getBundleId() { return bundleId; }
    public String getRunId() { return runId; }
    public int getItemCount() { return itemCount; }
    public String getCanonicalSha256() { return canonicalSha256; }
    public String getLocalPath() { return localPath; }
    public String getEndpoint() { return endpoint; }
    public String getState() { return state; }
    public Integer getHttpStatus() { return httpStatus; }
    public String getReceiverSha256() { return receiverSha256; }
    public String getCreatedAtUtc() { return createdAtUtc; }
    public String getTransferredAtUtc() { return transferredAtUtc; }
}
