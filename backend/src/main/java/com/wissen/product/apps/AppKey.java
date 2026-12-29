package com.wissen.product.apps;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Bench Tracker's key, read at the start. Only its hash is kept. */
@Slf4j
@Component
public class AppKey {

    private static final String SCHEME = "Bearer ";
    /** 32 or more visible ASCII characters. This also leaves out "not-set", which Terraform writes. */
    private static final Pattern USABLE = Pattern.compile("[!-~]{32,}");

    /** Null when no usable key is set: then nothing matches. */
    private final byte[] hash;

    AppKey(@Value("${APPS_BENCHTRACKER_KEY:}") String key) {
        boolean usable = USABLE.matcher(key).matches();
        if (!usable) {
            log.warn("No usable key in APPS_BENCHTRACKER_KEY, so calls from Bench Tracker are refused.");
        }
        hash = usable ? hashOf(key) : null;
    }

    /** Whether this is the value of an Authorization header that carries the key. */
    boolean opens(String authorization) {
        return hash != null && authorization.startsWith(SCHEME)
                && MessageDigest.isEqual(hash, hashOf(authorization.substring(SCHEME.length())));
    }

    private static byte[] hashOf(String text) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException missing) {
            throw new IllegalStateException("Every Java has SHA-256.", missing);
        }
    }
}
