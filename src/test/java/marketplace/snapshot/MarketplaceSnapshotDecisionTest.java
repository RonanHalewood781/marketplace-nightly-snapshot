package marketplace.snapshot;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public final class MarketplaceSnapshotDecisionTest {
    public static void main(String[] args) {
        LocalDate date = LocalDate.of(2026, 9, 9);
        assertEquals("marketplace/year=2026/month=09/snapshot-2026-09-09.json",
                MarketplaceSnapshotService.objectKey(date));

        MarketplaceSnapshot crossDate = new MarketplaceSnapshot(date, Instant.parse("2026-09-10T01:00:00Z"),
                List.of(), List.of(), List.of(
                new MarketplaceSnapshot.OrderHandoff("order-9", "seller-1", "buyer-2", date.minusDays(1))));
        try {
            MarketplaceSnapshotService.validate(crossDate);
            throw new AssertionError("Expected cross-date handoff to be rejected");
        } catch (IllegalArgumentException expected) {
            assertEquals("Order handoffs must match the snapshot business date", expected.getMessage());
        }
        System.out.println("MarketplaceSnapshotDecisionTest passed");
    }

    private static void assertEquals(Object expected, Object actual) {
        if (!expected.equals(actual)) throw new AssertionError("expected=" + expected + ", actual=" + actual);
    }
}
