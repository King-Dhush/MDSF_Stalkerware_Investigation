package sg.edu.np.mdsf.devicecaredemo.transfer;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import sg.edu.np.mdsf.devicecaredemo.LabContract;
import sg.edu.np.mdsf.devicecaredemo.model.BundleRecord;
import sg.edu.np.mdsf.devicecaredemo.util.Sha256;

public final class LocalReceiverClient {
    public TransferResult send(BundleRecord bundle) throws IOException {
        if (!LabContract.RECEIVER_URL.equals(bundle.getEndpoint())) {
            throw new IOException("Unexpected receiver endpoint");
        }
        File file = new File(bundle.getLocalPath());
        byte[] body = Sha256.readAtMost(file, LabContract.MAX_BUNDLE_BYTES);
        String localHash = Sha256.ofBytes(body);
        if (!localHash.equals(bundle.getCanonicalSha256())) {
            throw new IOException("Bundle hash changed before transfer");
        }

        HttpURLConnection connection = (HttpURLConnection) new URL(LabContract.RECEIVER_URL).openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(7000);
        connection.setDoOutput(true);
        connection.setUseCaches(false);
        connection.setInstanceFollowRedirects(false);
        connection.setFixedLengthStreamingMode(body.length);
        connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        connection.setRequestProperty("X-MDSF-Case", LabContract.CASE_ID);
        connection.setRequestProperty("X-Bundle-Id", bundle.getBundleId());
        connection.setRequestProperty("X-Bundle-SHA256", localHash);

        try {
            try (OutputStream output = connection.getOutputStream()) {
                output.write(body);
                output.flush();
            }
            int status = connection.getResponseCode();
            InputStream responseStream = status >= 400
                    ? connection.getErrorStream()
                    : connection.getInputStream();
            String response = responseStream == null ? "" : readUtf8(responseStream);
            return validateResponse(status, response, body.length, localHash);
        } finally {
            connection.disconnect();
        }
    }

    private static TransferResult validateResponse(int status, String response, int sentBytes,
                                                   String localHash) throws IOException {
        try {
            JSONObject json = new JSONObject(response);
            String receiverStatus = json.optString("status", "");
            int receivedBytes = json.optInt("received_bytes", -1);
            String receiverHash = json.optString("sha256", "").toLowerCase();
            boolean success = (status == 200 || status == 201)
                    && "stored".equals(receiverStatus)
                    && sentBytes == receivedBytes
                    && localHash.equals(receiverHash);
            String message = success
                    ? "Receiver stored byte-identical bundle"
                    : "Receiver response did not independently confirm the bundle";
            return new TransferResult(success, status, receivedBytes, receiverHash, message);
        } catch (JSONException invalid) {
            throw new IOException("Receiver returned invalid JSON (HTTP " + status + ")", invalid);
        }
    }

    private static String readUtf8(InputStream input) throws IOException {
        try (InputStream stream = input;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while ((read = stream.read(buffer)) != -1) {
                total += read;
                if (total > LabContract.MAX_RESPONSE_BYTES) {
                    throw new IOException("Receiver response exceeds size limit");
                }
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
