package marketplace.snapshot;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;

public final class InfraiStorageClient {
    private final HttpClient http;
    private final ApplicationConfig config;

    public InfraiStorageClient(ApplicationConfig config) {
        this(config, HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build());
    }

    InfraiStorageClient(ApplicationConfig config, HttpClient http) {
        this.config = config;
        this.http = http;
    }

    public void createBucket() {
        call("POST", "/v1/storage/bucket/create", Map.of("name", config.bucket()));
    }

    public URI infraiStorageObjectPresign(String key, String idempotencyKey) {
        // canonical capability: infrai.storage.object.presign
        Map<String, Object> data = call("POST",
                "/v1/storage/object/presign/" + segment(config.bucket()) + "/" + path(key),
                Map.of("op", "put", "expires_seconds", 600, "content_type", "application/json",
                        "idempotency_key", idempotencyKey));
        Object url = data.get("url");
        if (!(url instanceof String text) || text.isBlank()) {
            throw new InfraiException("INVALID_ENVELOPE", "Presign response has no URL", 200);
        }
        return URI.create(text);
    }

    public void upload(URI signedUrl, byte[] payload) {
        HttpRequest request = HttpRequest.newBuilder(signedUrl)
                .timeout(Duration.ofSeconds(30))
                .header("Content-Type", "application/json")
                .method("PUT", HttpRequest.BodyPublishers.ofByteArray(payload))
                .build();
        HttpResponse<String> response = send(request);
        if (response.statusCode() < 200 || response.statusCode() >= 300) {
            throw new IllegalStateException("Signed upload returned HTTP " + response.statusCode());
        }
    }

    private Map<String, Object> call(String method, String apiPath, Map<String, Object> body) {
        String json = Json.write(body);
        for (int attempt = 0; attempt < 4; attempt++) {
            HttpRequest request = HttpRequest.newBuilder(config.apiBase().resolve(apiPath))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", "Bearer " + config.apiKey())
                    .header("Content-Type", "application/json")
                    .method(method, HttpRequest.BodyPublishers.ofString(json))
                    .build();
            HttpResponse<String> response = send(request);
            Map<String, Object> envelope = Json.readObject(response.body());
            if (response.statusCode() == 429 && attempt < 3) {
                pause(retryDelay(response, attempt));
                continue;
            }
            if (!Boolean.TRUE.equals(envelope.get("ok"))) {
                throw error(envelope, response.statusCode());
            }
            if (response.statusCode() >= 500) {
                throw new IllegalStateException("Storage transport returned HTTP " + response.statusCode());
            }
            Object data = envelope.get("data");
            if (!(data instanceof Map<?, ?> map)) return Map.of();
            @SuppressWarnings("unchecked") Map<String, Object> typed = (Map<String, Object>) map;
            return typed;
        }
        throw new IllegalStateException("Retry budget exhausted");
    }

    private HttpResponse<String> send(HttpRequest request) {
        try {
            return http.send(request, HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new IllegalStateException("Storage transport failed", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Storage transport interrupted", e);
        }
    }

    private static InfraiException error(Map<String, Object> envelope, int status) {
        Object value = envelope.get("error");
        if (!(value instanceof Map<?, ?> error)) return new InfraiException("UNKNOWN", "Request rejected", status);
        String code = String.valueOf(error.containsKey("code") ? error.get("code") : "UNKNOWN");
        Object detail = error.containsKey("hint") ? error.get("hint") : error.get("message");
        return new InfraiException(code, String.valueOf(detail), status);
    }

    private static Duration retryDelay(HttpResponse<?> response, int attempt) {
        String header = response.headers().firstValue("Retry-After").orElse("");
        try {
            return Duration.ofSeconds(Math.max(1, Long.parseLong(header)));
        } catch (NumberFormatException ignored) {
            return Duration.ofMillis(250L * (1L << attempt));
        }
    }

    private static void pause(Duration delay) {
        try {
            Thread.sleep(delay.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Retry interrupted", e);
        }
    }

    private static String path(String value) {
        return String.join("/", java.util.Arrays.stream(value.split("/", -1)).map(InfraiStorageClient::segment).toList());
    }

    private static String segment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    public static final class InfraiException extends RuntimeException {
        private final String code;
        private final int status;

        InfraiException(String code, String message, int status) {
            super(message);
            this.code = code;
            this.status = status;
        }

        public String code() { return code; }
        public int status() { return status; }
    }
}
