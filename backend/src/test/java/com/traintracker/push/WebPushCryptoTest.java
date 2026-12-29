package com.traintracker.push;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.Signature;
import java.time.Instant;
import java.util.UUID;

import com.traintracker.alerts.Alert;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebPushCryptoTest {

    private static final String RECEIVER = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";

    /** The worked example in RFC 8291, section 5. */
    @Test
    void encryptsExactlyLikeTheStandard() throws Exception {
        KeyPair sender = WebPushCrypto.keyPair(
                WebPushCrypto.fromBase64("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"),
                WebPushCrypto.fromBase64("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw"));
        byte[] encrypted = WebPushCrypto.encrypt("When I grow up, I want to be a watermelon".getBytes(StandardCharsets.US_ASCII),
                WebPushCrypto.fromBase64(RECEIVER), WebPushCrypto.fromBase64("BTBZMqHH6r4Tts7J_aSIgg"), sender,
                WebPushCrypto.fromBase64("DGv6ra1nlYgDCS1FRnbzlw"));

        assertEquals("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8w"
                + "EqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN",
                WebPushCrypto.base64(encrypted));
    }

    @Test
    void signsSoThePushServiceCanCheckWhoSends() throws Exception {
        KeyPair identity = WebPushCrypto.newKeyPair();
        String header = WebPushCrypto.authorization("https://fcm.googleapis.com", "mailto:me@example.com",
                Instant.ofEpochSecond(1_800_000_000), identity);

        assertTrue(header.startsWith("vapid t="));
        String token = header.substring(8, header.indexOf(','));
        String signed = token.substring(0, token.lastIndexOf('.'));
        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initVerify(identity.getPublic());
        signature.update(signed.getBytes(StandardCharsets.US_ASCII));
        assertTrue(signature.verify(WebPushCrypto.fromBase64(token.substring(token.lastIndexOf('.') + 1))));
        String claims = new String(WebPushCrypto.fromBase64(signed.substring(signed.indexOf('.') + 1)), StandardCharsets.US_ASCII);
        assertEquals("{\"aud\":\"https://fcm.googleapis.com\",\"exp\":1800000000,\"sub\":\"mailto:me@example.com\"}", claims);
    }

    @Test
    void refusesKeysThatAreNotOnTheCurve() {
        byte[] broken = WebPushCrypto.fromBase64(RECEIVER);
        broken[10] ^= 1;
        assertThrows(Exception.class, () -> WebPushCrypto.encrypt(new byte[1], broken, new byte[16]));
    }

    @Test
    void callsOnlyPushServices() {
        assertTrue(PushService.isAllowed("https://fcm.googleapis.com/fcm/send/abc"));
        assertTrue(PushService.isAllowed("https://web.push.apple.com/abc"));
        assertFalse(PushService.isAllowed("http://fcm.googleapis.com/abc"));
        assertFalse(PushService.isAllowed("https://fcm.googleapis.com.evil.example/abc"));
        assertFalse(PushService.isAllowed("https://evilpush.apple.com/abc"));
        assertFalse(PushService.isAllowed("https://fcm.googleapis.com:8443/abc"));
        assertFalse(PushService.isAllowed("https://user@fcm.googleapis.com/abc"));
        assertFalse(PushService.isAllowed("https://169.254.169.254/latest"));
        assertFalse(PushService.isAllowed("not a url"));
        assertFalse(PushService.isAllowed(null));
    }

    @Test
    void writesSafeJson() {
        UUID trip = new UUID(0, 1);
        String json = PushService.json(new Alert(trip, "late-30", Alert.Kind.LATE, "\"Quoted\" \\ name", "Line\nbreak", Instant.EPOCH));
        assertEquals("{\"title\":\"\\\"Quoted\\\" \\\\ name\",\"body\":\"Line\\u000abreak\",\"tag\":\"" + trip + "-LATE\"}", json);
    }
}
