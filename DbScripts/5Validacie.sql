-- Len pre starsiu lokalnu schemu. Nova schema uz obsahuje tieto kontroly.
-- Existujuce data sa nemenia. Pri chybe oprav data a zopakuj skript.
DECLARE
    PROCEDURE pridaj(nazov VARCHAR2, prikaz VARCHAR2) IS
        pocet NUMBER;
    BEGIN
        SELECT COUNT(*) INTO pocet FROM user_constraints WHERE constraint_name = UPPER(nazov);
        IF pocet = 0 THEN
            EXECUTE IMMEDIATE prikaz;
        END IF;
    END;
BEGIN
    pridaj('faktura_suma_ck', 'ALTER TABLE faktura ADD CONSTRAINT faktura_suma_ck CHECK (suma_celkom >= 0) ENABLE VALIDATE');
    pridaj('faktura_splatnost_ck', 'ALTER TABLE faktura ADD CONSTRAINT faktura_splatnost_ck CHECK (TRUNC(datum_splatnosti) >= TRUNC(datum_vystavenia)) ENABLE VALIDATE');
    pridaj('polozka_mnozstvo_ck', 'ALTER TABLE polozka_faktury ADD CONSTRAINT polozka_mnozstvo_ck CHECK (mnozstvo IS NOT NULL AND mnozstvo > 0) ENABLE VALIDATE');
    pridaj('polozka_cena_ck', 'ALTER TABLE polozka_faktury ADD CONSTRAINT polozka_cena_ck CHECK (jednotkova_cena IS NOT NULL AND jednotkova_cena >= 0) ENABLE VALIDATE');
    pridaj('polozka_dph_ck', 'ALTER TABLE polozka_faktury ADD CONSTRAINT polozka_dph_ck CHECK (sadzba_dph BETWEEN 0 AND 100) ENABLE VALIDATE');
    pridaj('platba_suma_ck', 'ALTER TABLE platba ADD CONSTRAINT platba_suma_ck CHECK (suma > 0) ENABLE VALIDATE');
    pridaj('predpis_datum_ck', 'ALTER TABLE predpis ADD CONSTRAINT predpis_datum_ck CHECK (datum_do IS NULL OR (datum_od IS NOT NULL AND TRUNC(datum_do) >= TRUNC(datum_od))) ENABLE VALIDATE');
END;
/
