DROP TABLE predpis;
DROP TABLE platba;
DROP TABLE polozka_faktury;
DROP TABLE faktura;
DROP TABLE vysetrenie;
DROP TABLE zdravotna_karta;
DROP TABLE zviera;
DROP TABLE veterinar;
DROP TABLE majitel;
DROP TABLE osoba;

BEGIN
    EXECUTE IMMEDIATE 'DROP FUNCTION f_priemerny_rizikovy_index';
EXCEPTION
    WHEN OTHERS THEN
        IF SQLCODE != -4043 THEN
            RAISE;
        END IF;
END;
/

-- Odstrani zavisly typ pred dalsim vytvorenim T_ZDRAVOTNY_STAV.
BEGIN
    EXECUTE IMMEDIATE 'DROP TYPE t_zdravotny_stav_nt';
EXCEPTION
    WHEN OTHERS THEN
        IF SQLCODE != -4043 THEN
            RAISE;
        END IF;
END;
/
