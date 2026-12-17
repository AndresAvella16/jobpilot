package com.jobpilot.jobsearch.domain;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.text.Normalizer;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Clave de la segunda deduplicación (sección 3.2): SHA-256 en hexadecimal de {@code título|empresa|ubicación}
 * normalizados. La misma oferta publicada con otro {@code id} da la misma clave.
 */
public final class DedupKey {

    private static final Pattern DIACRITICS = Pattern.compile("\\p{M}+");

    /** Con UNICODE_CHARACTER_CLASS incluye el espacio de no separación (nbsp) del HTML de la fuente. */
    private static final Pattern SPACES = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);

    private DedupKey() {
    }

    /** {@code company} y {@code location} pueden ser null (la fuente no siempre los da); equivalen a vacío. */
    public static String of(String title, String company, String location) {
        Objects.requireNonNull(title, "title");
        return sha256(normalize(title) + "|" + normalize(company) + "|" + normalize(location));
    }

    /** Minúsculas, sin tildes ni otros diacríticos y con espacios simples. Los signos se conservan (C#, C++). */
    private static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String withoutDiacritics = DIACRITICS.matcher(Normalizer.normalize(text, Normalizer.Form.NFD)).replaceAll("");
        return SPACES.matcher(withoutDiacritics).replaceAll(" ").strip().toLowerCase(Locale.ROOT);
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
