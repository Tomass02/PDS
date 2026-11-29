SELECT m.id_majitel,
       o.meno,
       o.priezvisko,
       COUNT(*) AS pocet_faktur,
       COUNT(DISTINCT z.id_zviera) AS pocet_zvierat,
       SUM(f.suma_celkom) AS celkova_suma,
       MIN(f.datum_splatnosti) AS najstarsia_splatnost
FROM faktura f
JOIN vysetrenie v
    ON v.id_vysetrenie = f.id_vysetrenie
JOIN zdravotna_karta zk
    ON zk.id_zdravotna_karta = v.id_zdravotna_karta
JOIN zviera z
    ON z.id_zviera = zk.id_zviera
JOIN majitel m
    ON m.id_majitel = z.id_majitel
JOIN osoba o
    ON o.id_osoba = m.id_osoba
WHERE f.datum_splatnosti >= DATE '2025-01-01'
  AND f.datum_splatnosti <  DATE '2026-01-01'
  AND NOT EXISTS (
      SELECT 1
      FROM platba p
      WHERE p.id_faktura = f.id_faktura
  )
GROUP BY m.id_majitel, o.meno, o.priezvisko
ORDER BY celkova_suma DESC, m.id_majitel
FETCH FIRST 10 ROWS ONLY;


CREATE INDEX faktura_splatnost_report_ix
    ON faktura (datum_splatnosti, id_vysetrenie, id_faktura, suma_celkom);

CREATE INDEX vysetrenie_report_ix
    ON vysetrenie (id_vysetrenie, id_zdravotna_karta);

CREATE INDEX zviera_report_ix
    ON zviera (id_zviera, id_majitel);

-- Spustit po dokonceni prace s indexmi; pri spusteni celeho skriptu sa odstrania okamzite.
DROP INDEX faktura_splatnost_report_ix;
DROP INDEX vysetrenie_report_ix;
DROP INDEX zviera_report_ix;

SELECT COUNT(*) AS vsetky_faktury
FROM faktura;

--aktualizacia statistik
BEGIN
    DBMS_STATS.GATHER_TABLE_STATS('HODAS28', 'OSOBA', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS('HODAS28', 'MAJITEL', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS('HODAS28', 'ZVIERA', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS('HODAS28', 'ZDRAVOTNA_KARTA', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS('HODAS28', 'VYSETRENIE', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS('HODAS28', 'FAKTURA', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS('HODAS28', 'PLATBA', cascade => TRUE);
END;
/
