package sg.edu.np.mdsf.devicecaredemo.transfer;

import java.io.File;

public final class BundleArtifact {
    private final String bundleId;
    private final File file;
    private final int itemCount;
    private final String sha256;

    public BundleArtifact(String bundleId, File file, int itemCount, String sha256) {
        this.bundleId = bundleId;
        this.file = file;
        this.itemCount = itemCount;
        this.sha256 = sha256;
    }

    public String getBundleId() { return bundleId; }
    public File getFile() { return file; }
    public int getItemCount() { return itemCount; }
    public String getSha256() { return sha256; }
}
