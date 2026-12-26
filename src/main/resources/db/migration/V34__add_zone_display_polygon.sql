ALTER TABLE zone
    ADD COLUMN display_polygon GEOMETRY(MultiPolygon, 4326),
    ADD CONSTRAINT chk_zone_display_polygon
        CHECK (display_polygon IS NULL OR
            (NOT ST_IsEmpty(display_polygon) AND ST_IsValid(display_polygon)));

-- 원본 경계를 갱신한 권역은 공식 수면을 다시 적용할 때까지 새 원본 경계를 표시한다.
CREATE FUNCTION invalidate_zone_display_polygon() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    NEW.display_polygon := NULL;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_invalidate_zone_display_polygon
    BEFORE UPDATE OF polygon ON zone
    FOR EACH ROW
    WHEN (OLD.polygon IS DISTINCT FROM NEW.polygon)
    EXECUTE FUNCTION invalidate_zone_display_polygon();
