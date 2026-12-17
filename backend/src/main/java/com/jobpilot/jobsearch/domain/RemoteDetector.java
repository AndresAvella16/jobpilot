package com.jobpilot.jobsearch.domain;

import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Detecta si una oferta es en remoto (regla REMOTA de la HU-06). Java puro. "Híbrido" no cuenta como remoto, pero
 * "Hybrid/Remote" sí, porque contiene la palabra "Remote".
 */
public final class RemoteDetector {

    /** Sobre el texto ya normalizado: sin tildes y en minúsculas. */
    private static final Pattern REMOTE = Pattern.compile("\\b(?:remot[oa]s?|teletrabajo|remote)\\b");

    private RemoteDetector() {
    }

    /** {@code location} y {@code snippet} pueden ser null. */
    public static boolean isRemote(String title, String location, String snippet) {
        return Stream.of(TextNormalizer.normalize(title), TextNormalizer.normalize(location),
                TextNormalizer.normalize(snippet)).anyMatch(text -> REMOTE.matcher(text).find());
    }
}
