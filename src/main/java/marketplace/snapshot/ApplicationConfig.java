package marketplace.snapshot;

import java.net.URI;
import java.time.Clock;

public record ApplicationConfig(URI apiBase, String apiKey, String bucket, Clock clock) {
    public static ApplicationConfig fromEnvironment() {
        String apiKey = required("INFRAI_API_KEY");
        String bucket = System.getenv().getOrDefault("SNAPSHOT_BUCKET", "marketplace-nightly-snapshots");
        return new ApplicationConfig(URI.create("https://api.infrai.cc"), apiKey, bucket, Clock.systemUTC());
    }

    private static String required(String name) {
        String value = System.getenv(name);
        if (value == null || value.isBlank()) {
            throw new IllegalStateException(name + " must be set");
        }
        return value;
    }
}
