package com.jobpilot.jobsearch.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Objects;

/**
 * Clave de la segunda deduplicación (sección 3.2): SHA-256 en hexadecimal de {@code título|empresa|ubicación}
 * normalizados. La misma oferta publicada con otro {@code id} da la misma clave.
 */
public final class DedupKey {

    private DedupKey() {
    }

    /** {@code company} y {@code location} pueden ser null (la fuente no siempre los da); equivalen a vacío. */
    public static String of(String title, String company, String location) {
        Objects.requireNonNull(title, "title");
        return sha256(TextNormalizer.normalize(title) + "|" + TextNormalizer.normalize(company) + "|"
                + TextNormalizer.normalize(location));
    }

    private static String sha256(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("La JVM no tiene SHA-256", e);
        }
    }
}
