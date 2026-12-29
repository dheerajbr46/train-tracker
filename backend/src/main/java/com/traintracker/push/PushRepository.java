package com.traintracker.push;

import java.util.List;
import java.util.Optional;

public interface PushRepository {

    /** Saves a subscription, or moves it to this owner if the browser already had one. */
    void save(String ownerHash, PushSubscription subscription);

    void delete(String endpoint);

    List<PushSubscription> findByOwner(String ownerHash);

    /** This server's key pair, base64url. */
    record Identity(String publicKey, String privateKey) {
    }

    Optional<Identity> identity();

    void saveIdentity(Identity identity);
}
