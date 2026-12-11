-- DESTRUKTIVNE: odstrani lokalne tabulky veteriny aj s datami a prilohami.
-- Spustit ako vlastnik testovacej schemy v SQL Developer (F5) alebo SQL*Plus.
-- Oracle DDL robi implicitny COMMIT. ROLLBACK nevrati odstranene objekty.
-- Obelix a jeho tabulka LIEK zostanu zachovane.
-- Po resete spustit 1CreateDbSchema.sql, 2Checkpoint.sql a 4Reports.sql.
SET DEFINE ON
SHOW USER
ACCEPT ciel CHAR PROMPT 'Na potvrdenie resetu zadaj meno testovacej schemy: '
DECLARE
    PROCEDURE odstran(typ VARCHAR2, nazov VARCHAR2) IS
        pocet NUMBER;
    BEGIN
        SELECT COUNT(*) INTO pocet FROM user_objects
        WHERE object_type = typ AND object_name = nazov;
        IF pocet > 0 THEN
            EXECUTE IMMEDIATE 'DROP ' || typ || ' ' || nazov;
        END IF;
    END;
BEGIN
    IF NVL(UPPER(TRIM('&ciel')), '-') <> USER
       OR SYS_CONTEXT('USERENV', 'CURRENT_SCHEMA') <> USER
       OR USER IN ('SYS', 'SYSTEM') THEN
        RAISE_APPLICATION_ERROR(-20001, 'Reset zruseny. Skontroluj vlastnika schemy.');
    END IF;

    odstran('PACKAGE', 'PCK_VYSTUPY');
    odstran('PROCEDURE', 'P_VYPIS_ZVIERA');
    odstran('TABLE', 'PREDPIS');
    odstran('TABLE', 'PLATBA');
    odstran('TABLE', 'POLOZKA_FAKTURY');
    odstran('TABLE', 'FAKTURA');
    odstran('TABLE', 'VYSETRENIE');
    odstran('TABLE', 'ZDRAVOTNA_KARTA');
    odstran('TABLE', 'ZVIERA');
    odstran('TABLE', 'VETERINAR');
    odstran('TABLE', 'MAJITEL');
    odstran('TABLE', 'OSOBA');
    odstran('TYPE', 'T_ZDRAVOTNY_STAV');
    odstran('TYPE', 'T_ADRESA');

    -- Oracle moze k menu linku automaticky pripojit domenu.
    BEGIN
        EXECUTE IMMEDIATE 'DROP DATABASE LINK liek_obelix_link';
    EXCEPTION
        WHEN OTHERS THEN
            IF SQLCODE <> -2024 THEN RAISE; END IF;
    END;
END;
/
UNDEFINE ciel
