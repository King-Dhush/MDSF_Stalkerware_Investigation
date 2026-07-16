package sg.edu.np.mdsf.devicecaredemo.provider;

import java.util.Collections;
import java.util.List;

import sg.edu.np.mdsf.devicecaredemo.model.CollectedItem;

public final class ProviderQueryResult {
    private final List<CollectedItem> items;
    private final String collectedAtUtc;

    public ProviderQueryResult(List<CollectedItem> items, String collectedAtUtc) {
        this.items = Collections.unmodifiableList(items);
        this.collectedAtUtc = collectedAtUtc;
    }

    public List<CollectedItem> getItems() { return items; }
    public String getCollectedAtUtc() { return collectedAtUtc; }
}
