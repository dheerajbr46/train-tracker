package com.traintracker.push;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigInteger;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.AlgorithmParameters;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECParameterSpec;
import java.security.spec.ECPoint;
import java.security.spec.ECPrivateKeySpec;
import java.security.spec.ECPublicKeySpec;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;

/**
 * The cryptography of web push, using only what Java provides: messages encrypted so the push service can't
 * read them (RFC 8291), and a signature that says who sends them (RFC 8292).
 */
final class WebPushCrypto {

    private static final int KEY_BYTES = 32;
    private static final int RECORD_SIZE = 4096;
    private static final ECParameterSpec CURVE = curve();

    private WebPushCrypto() {
    }

    static KeyPair newKeyPair() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
            generator.initialize(new ECGenParameterSpec("secp256r1"));
            return generator.generateKeyPair();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    /** @param receiverKey the browser's public key, and {@code auth} the secret it shared with it, both decoded */
    static byte[] encrypt(byte[] message, byte[] receiverKey, byte[] auth) throws GeneralSecurityException {
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        return encrypt(message, receiverKey, auth, newKeyPair(), salt);
    }

    static byte[] encrypt(byte[] message, byte[] receiverKey, byte[] auth, KeyPair sender, byte[] salt)
            throws GeneralSecurityException {
        byte[] senderKey = encode((ECPublicKey) sender.getPublic());
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(sender.getPrivate());
        agreement.doPhase(publicKey(receiverKey), true);

        byte[] info = concat(ascii("WebPush: info\0"), receiverKey, senderKey);
        byte[] secret = derive(auth, agreement.generateSecret(), info, 32);
        byte[] contentKey = derive(salt, secret, ascii("Content-Encoding: aes128gcm\0"), 16);
        byte[] nonce = derive(salt, secret, ascii("Content-Encoding: nonce\0"), 12);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(contentKey, "AES"), new GCMParameterSpec(128, nonce));
        byte[] encrypted = cipher.doFinal(concat(message, new byte[]{2})); // The 2 marks the last record.
        return ByteBuffer.allocate(salt.length + 5 + senderKey.length + encrypted.length)
                .put(salt).putInt(RECORD_SIZE).put((byte) senderKey.length).put(senderKey).put(encrypted)
                .array();
    }

    /** The Authorization header for one push service. */
    static String authorization(String audience, String contact, Instant expires, KeyPair identity)
            throws GeneralSecurityException {
        String token = base64(ascii("{\"typ\":\"JWT\",\"alg\":\"ES256\"}")) + "." + base64(ascii(
                "{\"aud\":\"%s\",\"exp\":%d,\"sub\":\"%s\"}".formatted(audience, expires.getEpochSecond(), contact)));
        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(identity.getPrivate());
        signature.update(ascii(token));
        return "vapid t=" + token + "." + base64(signature.sign()) + ", k="
                + base64(encode((ECPublicKey) identity.getPublic()));
    }

    static KeyPair keyPair(byte[] publicKey, byte[] privateKey) throws GeneralSecurityException {
        return new KeyPair(publicKey(publicKey), KeyFactory.getInstance("EC")
                .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, privateKey), CURVE)));
    }

    /** @throws GeneralSecurityException if this isn't a point on the curve */
    static ECPublicKey publicKey(byte[] encoded) throws GeneralSecurityException {
        if (encoded.length != 2 * KEY_BYTES + 1 || encoded[0] != 4) {
            throw new GeneralSecurityException("Not an uncompressed P-256 key");
        }
        ECPoint point = new ECPoint(new BigInteger(1, Arrays.copyOfRange(encoded, 1, KEY_BYTES + 1)),
                new BigInteger(1, Arrays.copyOfRange(encoded, KEY_BYTES + 1, encoded.length)));
        return (ECPublicKey) KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(point, CURVE));
    }

    static byte[] encode(ECPublicKey key) {
        return concat(new byte[]{4}, fixed(key.getW().getAffineX()), fixed(key.getW().getAffineY()));
    }

    static byte[] encode(ECPrivateKey key) {
        return fixed(key.getS());
    }

    static String base64(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static byte[] fromBase64(String text) {
        return Base64.getUrlDecoder().decode(text.replace("=", ""));
    }

    /** HKDF with one block, which is all that is needed here. */
    private static byte[] derive(byte[] salt, byte[] secret, byte[] info, int length) throws GeneralSecurityException {
        byte[] key = hmac(salt, secret);
        return Arrays.copyOf(hmac(key, concat(info, new byte[]{1})), length);
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] fixed(BigInteger value) {
        byte[] bytes = value.toByteArray();
        byte[] result = new byte[KEY_BYTES];
        int length = Math.min(bytes.length, KEY_BYTES);
        System.arraycopy(bytes, bytes.length - length, result, KEY_BYTES - length, length);
        return result;
    }

    private static byte[] concat(byte[]... parts) {
        ByteBuffer all = ByteBuffer.allocate(Arrays.stream(parts).mapToInt(part -> part.length).sum());
        for (byte[] part : parts) {
            all.put(part);
        }
        return all.array();
    }

    private static byte[] ascii(String text) {
        return text.getBytes(StandardCharsets.US_ASCII);
    }

    private static ECParameterSpec curve() {
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp256r1"));
            return parameters.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
