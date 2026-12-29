package com.traintracker.push;

/**
 * Where one browser receives alerts.
 *
 * @param endpoint  address at the browser maker's push service
 * @param publicKey what to encrypt with, and {@code auth} a secret for it, both base64url
 */
public record PushSubscription(String endpoint, String publicKey, String auth) {
}
