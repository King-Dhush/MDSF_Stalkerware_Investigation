package sg.edu.np.mdsf.devicecaredemo.transfer;

public final class TransferResult {
    private final boolean success;
    private final int httpStatus;
    private final int receivedBytes;
    private final String receiverSha256;
    private final String message;

    public TransferResult(boolean success, int httpStatus, int receivedBytes,
                          String receiverSha256, String message) {
        this.success = success;
        this.httpStatus = httpStatus;
        this.receivedBytes = receivedBytes;
        this.receiverSha256 = receiverSha256;
        this.message = message;
    }

    public boolean isSuccess() { return success; }
    public int getHttpStatus() { return httpStatus; }
    public int getReceivedBytes() { return receivedBytes; }
    public String getReceiverSha256() { return receiverSha256; }
    public String getMessage() { return message; }
}
