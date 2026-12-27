package com.localpulse.auth;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.springframework.stereotype.Component;

/**
 * Phone numbers are only kept as a keyed hash. A plain hash would not help: there are few enough
 * Indian mobile numbers to try them all, so the key has to stay outside the database.
 */
@Component
public class PhoneHasher {

    private final SecretKeySpec key;

    public PhoneHasher(AuthProperties properties) {
        this.key = new SecretKeySpec(properties.phonePepper().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    public String hash(String value) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(key);
            return HexFormat.of().formatHex(mac.doFinal(value.getBytes(StandardCharsets.UTF_8)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}
