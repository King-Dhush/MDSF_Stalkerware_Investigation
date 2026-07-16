package sg.edu.np.mdsf.devicecaredemo.model;

public final class CollectedItem {
    private final String recordId;
    private final String evidenceType;
    private final String eventTimeUtc;
    private final String originalPayload;
    private final String workingPayload;
    private final String providerHash;
    private final String calculatedHash;
    private final String collectedAtUtc;
    private final String runId;

    public CollectedItem(String recordId, String evidenceType, String eventTimeUtc,
                         String originalPayload, String workingPayload, String providerHash,
                         String calculatedHash, String collectedAtUtc, String runId) {
        this.recordId = recordId;
        this.evidenceType = evidenceType;
        this.eventTimeUtc = eventTimeUtc;
        this.originalPayload = originalPayload;
        this.workingPayload = workingPayload;
        this.providerHash = providerHash;
        this.calculatedHash = calculatedHash;
        this.collectedAtUtc = collectedAtUtc;
        this.runId = runId;
    }

    public String getRecordId() { return recordId; }
    public String getEvidenceType() { return evidenceType; }
    public String getEventTimeUtc() { return eventTimeUtc; }
    public String getOriginalPayload() { return originalPayload; }
    public String getWorkingPayload() { return workingPayload; }
    public String getProviderHash() { return providerHash; }
    public String getCalculatedHash() { return calculatedHash; }
    public String getCollectedAtUtc() { return collectedAtUtc; }
    public String getRunId() { return runId; }
}
