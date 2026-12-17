package com.jobpilot.jobsearch.domain;

/** Motivo por el que una oferta no pasa el filtro, en el orden en que se aplican las reglas (HU-06). */
public enum FilterReason {
    ANTIGUA,
    REMOTA,
    OTRA_UBICACION,
    NIVEL_SENIOR,
    SIN_COINCIDENCIAS,
    DUPLICADA
}
