package sg.edu.np.mdsf.devicecaredemo.provider;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.os.Build;

import java.util.Locale;

import sg.edu.np.mdsf.devicecaredemo.LabContract;

public final class LabTargetValidator {
    private final Context context;

    public LabTargetValidator(Context context) {
        this.context = context.getApplicationContext();
    }

    public Result validate() {
        boolean emulator = isEmulator();
        boolean expectedApi = Build.VERSION.SDK_INT == Build.VERSION_CODES.N;
        ProviderInfo provider = context.getPackageManager().resolveContentProvider(
                LabContract.PROVIDER_AUTHORITY, PackageManager.GET_META_DATA);
        boolean providerPresent = provider != null;
        boolean packageMatches = providerPresent && LabContract.VICTIM_PACKAGE.equals(provider.packageName);
        boolean valid = emulator && expectedApi && packageMatches;

        StringBuilder detail = new StringBuilder();
        detail.append("API ").append(Build.VERSION.SDK_INT)
                .append(" · emulator ").append(emulator ? "confirmed" : "not confirmed");
        if (provider == null) {
            detail.append(" · provider missing");
        } else {
            detail.append(" · provider ").append(provider.exported ? "exported" : "not exported");
            detail.append(provider.readPermission == null
                    ? " · no read permission"
                    : " · read permission " + provider.readPermission);
        }
        return new Result(valid, emulator, expectedApi, providerPresent, packageMatches,
                provider != null && provider.exported,
                provider == null ? null : provider.readPermission,
                detail.toString());
    }

    private static boolean isEmulator() {
        String fingerprint = lower(Build.FINGERPRINT);
        String model = lower(Build.MODEL);
        String manufacturer = lower(Build.MANUFACTURER);
        String brand = lower(Build.BRAND);
        String device = lower(Build.DEVICE);
        String product = lower(Build.PRODUCT);
        String hardware = lower(Build.HARDWARE);
        return fingerprint.startsWith("generic")
                || fingerprint.contains("emulator")
                || model.contains("android sdk built for")
                || model.contains("sdk_gphone")
                || manufacturer.contains("genymotion")
                || (brand.startsWith("generic") && device.startsWith("generic"))
                || product.contains("sdk")
                || hardware.contains("goldfish")
                || hardware.contains("ranchu");
    }

    private static String lower(String value) {
        return value == null ? "" : value.toLowerCase(Locale.US);
    }

    public static final class Result {
        private final boolean valid;
        private final boolean emulator;
        private final boolean expectedApi;
        private final boolean providerPresent;
        private final boolean packageMatches;
        private final boolean providerExported;
        private final String readPermission;
        private final String detail;

        Result(boolean valid, boolean emulator, boolean expectedApi, boolean providerPresent,
               boolean packageMatches, boolean providerExported, String readPermission, String detail) {
            this.valid = valid;
            this.emulator = emulator;
            this.expectedApi = expectedApi;
            this.providerPresent = providerPresent;
            this.packageMatches = packageMatches;
            this.providerExported = providerExported;
            this.readPermission = readPermission;
            this.detail = detail;
        }

        public boolean isValid() { return valid; }
        public boolean isEmulator() { return emulator; }
        public boolean isExpectedApi() { return expectedApi; }
        public boolean isProviderPresent() { return providerPresent; }
        public boolean isPackageMatches() { return packageMatches; }
        public boolean isProviderExported() { return providerExported; }
        public String getReadPermission() { return readPermission; }
        public String getDetail() { return detail; }
    }
}
