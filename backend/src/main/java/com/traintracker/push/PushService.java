package com.traintracker.push;

import com.traintracker.alerts.Alert;
import com.traintracker.alerts.Notifier;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.Executor;

/** Sends alerts to phones and computers through the push service each browser comes with. */
public class PushService implements Notifier {

    /**
     * The push services of Chrome, Safari, Firefox and Edge. Browsers tell us where to send alerts, so without
     * this list anybody could make the server call any address, including ones only it can reach.
     */
    private static final List<String> ALLOWED_HOSTS = List.of("fcm.googleapis.com", "push.apple.com",
            "push.services.mozilla.com", "notify.windows.com");
    private static final Duration TIMEOUT = Duration.ofSeconds(10);
    /** An alert that can't be delivered within this time is no longer worth waking somebody for. */
    private static final Duration LIFETIME = Duration.ofHours(1);
    private static final Duration SIGNATURE_LIFETIME = Duration.ofHours(12);

    private static final System.Logger log = System.getLogger(PushService.class.getName());

    private final PushRepository repository;
    private final HttpClient http;
    private final String contact;
    private final Executor executor;
    private volatile KeyPair identity;

    /** @param contact address or website where a push service can reach whoever runs this server */
    public PushService(PushRepository repository, HttpClient http, String contact, Executor executor) {
        this.repository = repository;
        this.http = http;
        this.contact = contact;
        this.executor = executor;
    }

    /** What a browser needs to subscribe. */
    public String publicKey() {
        return WebPushCrypto.base64(WebPushCrypto.encode((ECPublicKey) identity().getPublic()));
    }

    public void subscribe(String ownerHash, PushSubscription subscription) {
        if (!isAllowed(subscription.endpoint())) {
            throw new IllegalArgumentException("Unknown push service");
        }
        try {
            WebPushCrypto.publicKey(WebPushCrypto.fromBase64(subscription.publicKey()));
            if (WebPushCrypto.fromBase64(subscription.auth()).length != 16) {
                throw new IllegalArgumentException("Invalid secret");
            }
        } catch (GeneralSecurityException e) {
            throw new IllegalArgumentException("Invalid key", e);
        }
        repository.save(ownerHash, subscription);
    }

    public void unsubscribe(String endpoint) {
        repository.delete(endpoint);
    }

    @Override
    public void send(String ownerHash, Alert alert) {
        for (PushSubscription subscription : repository.findByOwner(ownerHash)) {
            executor.execute(() -> deliver(subscription, alert));
        }
    }

    private void deliver(PushSubscription subscription, Alert alert) {
        try {
            URI endpoint = URI.create(subscription.endpoint());
            byte[] body = WebPushCrypto.encrypt(json(alert).getBytes(StandardCharsets.UTF_8),
                    WebPushCrypto.fromBase64(subscription.publicKey()), WebPushCrypto.fromBase64(subscription.auth()));
            HttpRequest request = HttpRequest.newBuilder(endpoint)
                    .timeout(TIMEOUT)
                    .header("Content-Encoding", "aes128gcm")
                    .header("Content-Type", "application/octet-stream")
                    .header("TTL", String.valueOf(LIFETIME.toSeconds()))
                    .header("Urgency", "high")
                    .header("Authorization", WebPushCrypto.authorization("https://" + endpoint.getAuthority(), contact,
                            Instant.now().plus(SIGNATURE_LIFETIME), identity()))
                    .POST(HttpRequest.BodyPublishers.ofByteArray(body))
                    .build();
            int status = http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
            if (status == 404 || status == 410) {
                repository.delete(subscription.endpoint()); // The browser unsubscribed.
            } else if (status >= 300) {
                log.log(System.Logger.Level.WARNING, "Push service " + endpoint.getHost() + " answered " + status);
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // The alert is still in the app, so a failed push must not stop anything.
            log.log(System.Logger.Level.WARNING, "Could not push an alert", e);
        }
    }

    static boolean isAllowed(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)
                    && ALLOWED_HOSTS.stream().anyMatch(allowed -> host.equals(allowed) || host.endsWith("." + allowed));
        } catch (IllegalArgumentException | NullPointerException e) {
            return false;
        }
    }

    static String json(Alert alert) {
        return "{\"title\":%s,\"body\":%s,\"tag\":%s}"
                .formatted(quoted(alert.title()), quoted(alert.body()), quoted(alert.tripId() + "-" + alert.kind()));
    }

    private static String quoted(String text) {
        StringBuilder result = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            if (c == '"' || c == '\\') {
                result.append('\\').append(c);
            } else if (c < ' ') {
                result.append("\\u%04x".formatted((int) c));
            } else {
                result.append(c);
            }
        }
        return result.append('"').toString();
    }

    private KeyPair identity() {
        KeyPair known = identity;
        return known != null ? known : loadIdentity();
    }

    private synchronized KeyPair loadIdentity() {
        if (identity == null) {
            PushRepository.Identity saved = repository.identity().orElseGet(this::createIdentity);
            try {
                identity = WebPushCrypto.keyPair(WebPushCrypto.fromBase64(saved.publicKey()),
                        WebPushCrypto.fromBase64(saved.privateKey()));
            } catch (GeneralSecurityException e) {
                throw new IllegalStateException("The saved push identity is unusable", e);
            }
        }
        return identity;
    }

    private PushRepository.Identity createIdentity() {
        KeyPair created = WebPushCrypto.newKeyPair();
        PushRepository.Identity identity = new PushRepository.Identity(
                WebPushCrypto.base64(WebPushCrypto.encode((ECPublicKey) created.getPublic())),
                WebPushCrypto.base64(WebPushCrypto.encode((ECPrivateKey) created.getPrivate())));
        repository.saveIdentity(identity);
        return identity;
    }
}
