-- JP-DB-02 · Búsqueda automática de ofertas (F6, opcional; sección 3.2 del readme).
--
-- Solo crea tablas nuevas: no cambia ninguna de las del MVP. Mismas convenciones que V1, con dos excepciones:
--   · external_offers es un catálogo común a todos los usuarios (datos públicos de la fuente): no cuelga de ninguno.
--   · job_source_daily_usage es un contador con clave natural (fuente + día), sin UUID.
--
-- El CASE de los CHECK sobre keywords evita que jsonb_array_length falle con un error que no es de restricción si el
-- valor no es un array: PostgreSQL no garantiza el orden de evaluación de un AND (ver también V3).

-- ---------------------------------------------------------------------------
-- job_search_preferences
-- ---------------------------------------------------------------------------
CREATE TABLE job_search_preferences (
    user_id        UUID         NOT NULL,
    enabled        BOOLEAN      NOT NULL DEFAULT false,
    keywords       JSONB        NOT NULL DEFAULT '[]'::jsonb,
    city           VARCHAR(120),
    radius_km      SMALLINT     NOT NULL DEFAULT 26,
    accepts_remote BOOLEAN      NOT NULL DEFAULT false,
    last_search_at TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_job_search_preferences PRIMARY KEY (user_id),
    CONSTRAINT fk_job_search_preferences_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_job_search_preferences_keywords CHECK (
        CASE WHEN jsonb_typeof(keywords) = 'array' THEN jsonb_array_length(keywords) <= 3 ELSE false END),
    CONSTRAINT ck_job_search_preferences_enabled_keywords CHECK (
        NOT enabled
        OR CASE WHEN jsonb_typeof(keywords) = 'array' THEN jsonb_array_length(keywords) >= 1 ELSE false END),
    CONSTRAINT ck_job_search_preferences_enabled_city CHECK (NOT enabled OR city IS NOT NULL),
    CONSTRAINT ck_job_search_preferences_radius_km CHECK (radius_km IN (0, 4, 8, 16, 26, 40, 80))
);

-- Búsqueda diaria: usuarios activados, primero los que llevan más tiempo sin una búsqueda completa.
CREATE INDEX ix_job_search_preferences_last_search
    ON job_search_preferences (last_search_at NULLS FIRST) WHERE enabled;

-- ---------------------------------------------------------------------------
-- external_offers
-- ---------------------------------------------------------------------------
CREATE TABLE external_offers (
    id              UUID          NOT NULL,
    source          VARCHAR(12)   NOT NULL,
    external_id     VARCHAR(40)   NOT NULL,
    title           VARCHAR(300)  NOT NULL,
    company         VARCHAR(200),
    location        VARCHAR(200),
    snippet         TEXT,
    salary_text     VARCHAR(120),
    publisher       VARCHAR(120),
    link            VARCHAR(2048) NOT NULL,
    posted_on       DATE,
    remote_detected BOOLEAN       NOT NULL,
    first_seen_at   TIMESTAMPTZ   NOT NULL DEFAULT now(),
    CONSTRAINT pk_external_offers PRIMARY KEY (id),
    -- Primera deduplicación: una oferta de la fuente se guarda una sola vez.
    CONSTRAINT uq_external_offers_source_external_id UNIQUE (source, external_id),
    CONSTRAINT ck_external_offers_source CHECK (source IN ('JOOBLE', 'FAKE')),
    CONSTRAINT ck_external_offers_snippet_length CHECK (char_length(snippet) <= 1000)
);

-- ---------------------------------------------------------------------------
-- offer_suggestions
-- ---------------------------------------------------------------------------
CREATE TABLE offer_suggestions (
    id                UUID         NOT NULL,
    user_id           UUID         NOT NULL,
    external_offer_id UUID         NOT NULL,
    status            VARCHAR(12)  NOT NULL,
    filter_reason     VARCHAR(20),
    -- SHA-256 en hexadecimal de título, empresa y ubicación normalizados (DedupKey en Java).
    dedup_key         CHAR(64)     NOT NULL,
    matched_skills    JSONB        NOT NULL DEFAULT '[]'::jsonb,
    match_count       SMALLINT     NOT NULL,
    -- Ciudad y radio con los que se buscó: permiten volver a filtrar si el usuario los cambia.
    search_location   VARCHAR(120) NOT NULL,
    search_radius_km  SMALLINT     NOT NULL,
    job_offer_id      UUID,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT pk_offer_suggestions PRIMARY KEY (id),
    CONSTRAINT fk_offer_suggestions_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT fk_offer_suggestions_external_offer FOREIGN KEY (external_offer_id) REFERENCES external_offers (id),
    -- La oferta importada es siempre del mismo usuario. Al borrarla solo se vacía job_offer_id, no user_id.
    CONSTRAINT fk_offer_suggestions_job_offer_owner FOREIGN KEY (job_offer_id, user_id)
        REFERENCES job_offers (id, user_id) ON DELETE SET NULL (job_offer_id),
    CONSTRAINT uq_offer_suggestions_user_external_offer UNIQUE (user_id, external_offer_id),
    -- Una oferta importada viene de una sola sugerencia; cubre también la FK compuesta.
    CONSTRAINT uq_offer_suggestions_job_offer UNIQUE (job_offer_id),
    CONSTRAINT ck_offer_suggestions_status CHECK (status IN ('NUEVA', 'INTERESA', 'DESCARTADA', 'FILTRADA')),
    CONSTRAINT ck_offer_suggestions_filter_reason CHECK (filter_reason IN
        ('ANTIGUA', 'REMOTA', 'OTRA_UBICACION', 'NIVEL_SENIOR', 'SIN_COINCIDENCIAS', 'DUPLICADA')),
    CONSTRAINT ck_offer_suggestions_reason_only_if_filtered
        CHECK ((status = 'FILTRADA') = (filter_reason IS NOT NULL)),
    -- CHAR(64) rellena con espacios una clave corta: el formato la rechaza.
    CONSTRAINT ck_offer_suggestions_dedup_key_format CHECK (dedup_key ~ '^[0-9a-f]{64}$'),
    CONSTRAINT ck_offer_suggestions_matched_skills_array CHECK (jsonb_typeof(matched_skills) = 'array'),
    CONSTRAINT ck_offer_suggestions_match_count CHECK (match_count >= 0),
    CONSTRAINT ck_offer_suggestions_search_radius_km CHECK (search_radius_km IN (0, 4, 8, 16, 26, 40, 80)),
    CONSTRAINT ck_offer_suggestions_job_offer_status
        CHECK (job_offer_id IS NULL OR status IN ('INTERESA', 'DESCARTADA'))
);

-- Segunda deduplicación: una sola sugerencia no filtrada por título + empresa + ubicación.
CREATE UNIQUE INDEX ux_offer_suggestions_user_dedup_key
    ON offer_suggestions (user_id, dedup_key) WHERE status <> 'FILTRADA';

-- "Ofertas para ti": por estado y coincidencias; cubre también la FK de user_id.
CREATE INDEX ix_offer_suggestions_user_status_match ON offer_suggestions (user_id, status, match_count DESC);
CREATE INDEX ix_offer_suggestions_external_offer ON offer_suggestions (external_offer_id);

-- ---------------------------------------------------------------------------
-- job_source_daily_usage
-- ---------------------------------------------------------------------------
CREATE TABLE job_source_daily_usage (
    source         VARCHAR(12) NOT NULL,
    usage_date     DATE        NOT NULL,
    requests_count SMALLINT    NOT NULL DEFAULT 0,
    CONSTRAINT pk_job_source_daily_usage PRIMARY KEY (source, usage_date),
    CONSTRAINT ck_job_source_daily_usage_source CHECK (source IN ('JOOBLE', 'FAKE')),
    CONSTRAINT ck_job_source_daily_usage_requests_count CHECK (requests_count >= 0)
);
