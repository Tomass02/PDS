-- Spustite v scheme aplikacie po vytvoreni tabuliek.
CREATE OR REPLACE PACKAGE pck_vystupy AS
    TYPE t_mesacny_zaznam IS RECORD (
        mesiac DATE,
        pocet  NUMBER
    );
    TYPE t_mesacne_vysledky IS TABLE OF t_mesacny_zaznam;
    FUNCTION vysetrenia_po_mesiacoch(p_rok NUMBER)
        RETURN t_mesacne_vysledky PIPELINED;
END pck_vystupy;
/

CREATE OR REPLACE PACKAGE BODY pck_vystupy AS
    FUNCTION vysetrenia_po_mesiacoch(p_rok NUMBER)
        RETURN t_mesacne_vysledky PIPELINED IS
        v_zaciatok DATE := TO_DATE(TO_CHAR(p_rok, 'FM0000') || '0101', 'YYYYMMDD');
        v_vysledky t_mesacne_vysledky;
        v_riadok t_mesacny_zaznam;
        v_index PLS_INTEGER := 1;
    BEGIN
        SELECT TRUNC(datum_cas_vysetrenia, 'MM'), COUNT(*)
        BULK COLLECT INTO v_vysledky
        FROM vysetrenie
        WHERE datum_cas_vysetrenia >= v_zaciatok
          AND datum_cas_vysetrenia < ADD_MONTHS(v_zaciatok, 12)
        GROUP BY TRUNC(datum_cas_vysetrenia, 'MM')
        ORDER BY TRUNC(datum_cas_vysetrenia, 'MM');

        FOR i IN 0 .. 11 LOOP
            v_riadok.mesiac := ADD_MONTHS(v_zaciatok, i);
            v_riadok.pocet := 0;
            IF v_index <= v_vysledky.COUNT
                AND v_vysledky(v_index).mesiac = v_riadok.mesiac THEN
                v_riadok.pocet := v_vysledky(v_index).pocet;
                v_index := v_index + 1;
            END IF;
            PIPE ROW (v_riadok);
        END LOOP;
        RETURN;
    END vysetrenia_po_mesiacoch;
END pck_vystupy;
/
SHOW ERRORS PACKAGE BODY pck_vystupy
