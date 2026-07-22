package sg.edu.np.mdsf.devicecaredemo.transfer;

import android.content.Context;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import sg.edu.np.mdsf.devicecaredemo.LabContract;
import sg.edu.np.mdsf.devicecaredemo.model.CollectedItem;
import sg.edu.np.mdsf.devicecaredemo.util.CanonicalJson;
import sg.edu.np.mdsf.devicecaredemo.util.Sha256;

public final class DeterministicBundleBuilder {
    private final Context context;

    public DeterministicBundleBuilder(Context context) {
        this.context = context.getApplicationContext();
    }

    public BundleArtifact build(List<CollectedItem> items) throws IOException {
        if (items.size() != LabContract.EXPECTED_RECORD_COUNT) {
            throw new IOException("Exactly seven validated records are required");
        }
        String runId = items.get(0).getRunId();
        for (CollectedItem item : items) {
            if (!runId.equals(item.getRunId())) {
                throw new IOException("Records from different runs cannot be bundled");
            }
        }

        String preimage = CanonicalJson.buildBundle("PENDING", runId, items);
        String bundleId = "BND-" + Sha256.ofUtf8(preimage).substring(0, 16).toUpperCase();
        byte[] bytes = CanonicalJson.buildBundle(bundleId, runId, items)
                .getBytes(StandardCharsets.UTF_8);
        if (bytes.length > LabContract.MAX_BUNDLE_BYTES) {
            throw new IOException("Bundle exceeds the laboratory size limit");
        }
        String sha256 = Sha256.ofBytes(bytes);

        File directory = new File(context.getFilesDir(), "bundles");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Unable to create the private bundle directory");
        }
        File output = new File(directory, bundleId + ".json");
        if (output.exists()) {
            throw new IOException("Reset the run before rebuilding this bundle");
        }
        try (FileOutputStream stream = new FileOutputStream(output, false)) {
            stream.write(bytes);
            stream.getFD().sync();
        }
        if (!sha256.equals(Sha256.ofFile(output))) {
            throw new IOException("Saved bundle failed post-write hash verification");
        }
        return new BundleArtifact(bundleId, output, items.size(), sha256);
    }
}
