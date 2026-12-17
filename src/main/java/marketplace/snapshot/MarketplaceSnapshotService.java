package marketplace.snapshot;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class MarketplaceSnapshotService {
    private final InfraiStorageClient storage;
    private final Clock clock;

    public MarketplaceSnapshotService(InfraiStorageClient storage, Clock clock) {
        this.storage = storage;
        this.clock = clock;
    }

    public SnapshotReceipt publish(MarketplaceSnapshot snapshot) {
        validate(snapshot);
        String key = objectKey(snapshot.businessDate());
        byte[] payload = encode(snapshot).getBytes(StandardCharsets.UTF_8);
        URI signedUrl = storage.infraiStorageObjectPresign(key, "marketplace-snapshot-" + snapshot.businessDate());
        storage.upload(signedUrl, payload);
        return new SnapshotReceipt(key, snapshot.businessDate(), payload.length,
                snapshot.sellerAssets().size(), snapshot.buyerUpdates().size(), snapshot.orderHandoffs().size());
    }

    public static String objectKey(LocalDate date) {
        return "marketplace/year=" + date.getYear() + "/month=" + String.format("%02d", date.getMonthValue())
                + "/snapshot-" + date + ".json";
    }

    static void validate(MarketplaceSnapshot snapshot) {
        if (snapshot.businessDate().isAfter(LocalDate.now(Clock.systemUTC()))) {
            throw new IllegalArgumentException("Business date cannot be in the future");
        }
        boolean crossDate = snapshot.orderHandoffs().stream()
                .anyMatch(handoff -> !handoff.effectiveDate().equals(snapshot.businessDate()));
        if (crossDate) throw new IllegalArgumentException("Order handoffs must match the snapshot business date");
    }

    private String encode(MarketplaceSnapshot snapshot) {
        Map<String, Object> document = new LinkedHashMap<>();
        document.put("schema_version", 1);
        document.put("business_date", snapshot.businessDate().toString());
        document.put("generated_at", snapshot.generatedAt().toString());
        document.put("seller_assets", snapshot.sellerAssets().stream().map(asset -> Map.of(
                "seller_id", asset.sellerId(), "asset_id", asset.assetId(), "state", asset.state())).toList());
        document.put("buyer_updates", snapshot.buyerUpdates().stream().map(update -> Map.of(
                "buyer_id", update.buyerId(), "update_id", update.updateId(),
                "consent_reference", update.consentReference())).toList());
        document.put("order_handoffs", snapshot.orderHandoffs().stream().map(handoff -> Map.of(
                "order_id", handoff.orderId(), "seller_id", handoff.sellerId(), "buyer_id", handoff.buyerId(),
                "effective_date", handoff.effectiveDate().toString())).toList());
        return Json.write(document);
    }

    public record SnapshotReceipt(String objectKey, LocalDate businessDate, long bytes,
                                  int sellerAssetCount, int buyerUpdateCount, int orderHandoffCount) {}
}
