package com.jobpilot.jobsearch;

/** Búsqueda de un puesto en una ciudad. {@code radiusKm} es uno de los valores que admite la fuente (sección 3.2). */
public record JobQuery(String keyword, String city, int radiusKm) {
}
