package marketplace.snapshot;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record MarketplaceSnapshot(
        LocalDate businessDate,
        Instant generatedAt,
        List<SellerAsset> sellerAssets,
        List<BuyerUpdate> buyerUpdates,
        List<OrderHandoff> orderHandoffs) {

    public record SellerAsset(String sellerId, String assetId, String state) {}
    public record BuyerUpdate(String buyerId, String updateId, String consentReference) {}
    public record OrderHandoff(String orderId, String sellerId, String buyerId, LocalDate effectiveDate) {}
}
