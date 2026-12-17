package marketplace.snapshot;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class NightlySnapshotCommand {
    private NightlySnapshotCommand() {}

    public static void main(String[] args) {
        ApplicationConfig config = ApplicationConfig.fromEnvironment();
        InfraiStorageClient storage = new InfraiStorageClient(config);
        if (args.length == 1 && "setup".equals(args[0])) {
            storage.createBucket();
            System.out.println("Snapshot bucket created: " + config.bucket());
            return;
        }

        LocalDate date = args.length == 0 ? LocalDate.now(config.clock()).minusDays(1) : LocalDate.parse(args[0]);
        MarketplaceSnapshot snapshot = sampleExtract(date);
        MarketplaceSnapshotService.SnapshotReceipt receipt =
                new MarketplaceSnapshotService(storage, config.clock()).publish(snapshot);
        System.out.println(Json.write(java.util.Map.of(
                "object_key", receipt.objectKey(),
                "business_date", receipt.businessDate().toString(),
                "bytes", receipt.bytes(),
                "seller_assets", receipt.sellerAssetCount(),
                "buyer_updates", receipt.buyerUpdateCount(),
                "order_handoffs", receipt.orderHandoffCount())));
    }

    private static MarketplaceSnapshot sampleExtract(LocalDate date) {
        return new MarketplaceSnapshot(date, Instant.now(),
                List.of(new MarketplaceSnapshot.SellerAsset("seller-1042", "catalog-88", "active")),
                List.of(new MarketplaceSnapshot.BuyerUpdate("buyer-720", "profile-19", "consent-2026-41")),
                List.of(new MarketplaceSnapshot.OrderHandoff("order-55018", "seller-1042", "buyer-720", date)));
    }
}
