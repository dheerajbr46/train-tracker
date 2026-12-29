package com.traintracker.push;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Repository
public class JdbcPushRepository implements PushRepository {

    private final JdbcClient jdbc;

    public JdbcPushRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional
    public void save(String ownerHash, PushSubscription subscription) {
        delete(subscription.endpoint());
        jdbc.sql("""
                        INSERT INTO push_subscriptions (id, owner_hash, endpoint, public_key, auth)
                        VALUES (:id, :owner, :endpoint, :publicKey, :auth)
                        """)
                .param("id", id(subscription.endpoint()))
                .param("owner", ownerHash)
                .param("endpoint", subscription.endpoint())
                .param("publicKey", subscription.publicKey())
                .param("auth", subscription.auth())
                .update();
    }

    @Override
    public void delete(String endpoint) {
        jdbc.sql("DELETE FROM push_subscriptions WHERE id = :id").param("id", id(endpoint)).update();
    }

    @Override
    public List<PushSubscription> findByOwner(String ownerHash) {
        return jdbc.sql("SELECT endpoint, public_key, auth FROM push_subscriptions WHERE owner_hash = :owner")
                .param("owner", ownerHash)
                .query((row, number) -> new PushSubscription(row.getString("endpoint"), row.getString("public_key"),
                        row.getString("auth")))
                .list();
    }

    @Override
    public Optional<Identity> identity() {
        return jdbc.sql("SELECT public_key, private_key FROM push_identity WHERE id = 1")
                .query((row, number) -> new Identity(row.getString("public_key"), row.getString("private_key")))
                .optional();
    }

    @Override
    public void saveIdentity(Identity identity) {
        jdbc.sql("INSERT INTO push_identity (id, public_key, private_key) VALUES (1, :publicKey, :privateKey)")
                .param("publicKey", identity.publicKey())
                .param("privateKey", identity.privateKey())
                .update();
    }

    private static String id(String endpoint) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(endpoint.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every Java platform provides SHA-256", e);
        }
    }
}
