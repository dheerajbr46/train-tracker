package com.traintracker.api;

import com.traintracker.trips.InvalidTripException;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/** The key a browser uses instead of an account. Only its hash is stored, so the database can't reveal it. */
public final class TravellerKey {

    private static final int MIN_LENGTH = 32;
    private static final int MAX_LENGTH = 128;

    private TravellerKey() {
    }

    public static String hash(String key) {
        if (key.length() < MIN_LENGTH || key.length() > MAX_LENGTH) {
            throw new InvalidTripException("Invalid traveller key");
        }
        return sha256(key);
    }

    /**
     * The secret part of a trip's link. Worked out from the key rather than stored, so the owner can always get
     * the same link again, and nobody else can.
     */
    static String shareToken(String key, UUID tripId) {
        return sha256("share " + tripId + " " + key).substring(0, 40);
    }

    static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform provides SHA-256", e);
        }
    }
}
