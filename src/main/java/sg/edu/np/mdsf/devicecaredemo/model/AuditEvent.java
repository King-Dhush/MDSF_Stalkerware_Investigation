package sg.edu.np.mdsf.devicecaredemo.model;

public final class AuditEvent {
    private final long sequence;
    private final String runId;
    private final String eventType;
    private final String eventTimeUtc;
    private final String detailJson;
    private final String previousHash;
    private final String eventHash;

    public AuditEvent(long sequence, String runId, String eventType, String eventTimeUtc,
                      String detailJson, String previousHash, String eventHash) {
        this.sequence = sequence;
        this.runId = runId;
        this.eventType = eventType;
        this.eventTimeUtc = eventTimeUtc;
        this.detailJson = detailJson;
        this.previousHash = previousHash;
        this.eventHash = eventHash;
    }

    public long getSequence() { return sequence; }
    public String getRunId() { return runId; }
    public String getEventType() { return eventType; }
    public String getEventTimeUtc() { return eventTimeUtc; }
    public String getDetailJson() { return detailJson; }
    public String getPreviousHash() { return previousHash; }
    public String getEventHash() { return eventHash; }
}
