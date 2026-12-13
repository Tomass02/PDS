package sk.uniza.veterina.repository;

import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class StatisticalReports {
    public enum Period { ALL, START, RANGE }

    public record Definition(String id, String title, String description, List<String> columns,
                             Period period, String sql) {
        public boolean isYearly() {
            return period != Period.ALL;
        }
    }

    private static final List<Definition> REPORTS = List.of(
        new Definition("vysetrenia-po-mesiacoch", "Vyšetrenia po mesiacoch", "Za zvolený rok zobrazí všetkých 12 mesiacov vrátane mesiacov bez vyšetrení.",
                List.of("Mesiac", "Počet vyšetrení"),
                Period.START, """
                SELECT TO_CHAR(m.mesiac, 'YYYY-MM'), COUNT(v.id_vysetrenie)
                FROM (
                    SELECT ADD_MONTHS(?, LEVEL - 1) mesiac
                    FROM dual CONNECT BY LEVEL <= 12
                ) m
                LEFT JOIN vysetrenie v ON v.datum_cas_vysetrenia >= m.mesiac
                                     AND v.datum_cas_vysetrenia < ADD_MONTHS(m.mesiac, 1)
                GROUP BY m.mesiac
                ORDER BY m.mesiac
                """),
        new Definition("vytazenost-veterinarov", "Vyťaženosť veterinárov", "Poradie podľa počtu vyšetrení za rok. Pri rovnakom počte majú veterinári rovnaké poradie.",
                List.of("Poradie", "Veterinár", "Vyšetrenia", "Zvieratá"),
                Period.RANGE, """
                SELECT RANK() OVER (ORDER BY COUNT(v.id_vysetrenie) DESC),
                       o.meno || ' ' || o.priezvisko,
                       COUNT(v.id_vysetrenie), COUNT(DISTINCT k.id_zviera)
                FROM veterinar l JOIN osoba o ON o.id_osoba = l.id_osoba
                LEFT JOIN vysetrenie v ON v.id_veterinar = l.id_veterinar
                    AND v.datum_cas_vysetrenia >= ? AND v.datum_cas_vysetrenia < ?
                LEFT JOIN zdravotna_karta k ON k.id_zdravotna_karta = v.id_zdravotna_karta
                GROUP BY l.id_veterinar, o.meno, o.priezvisko
                ORDER BY 1, l.id_veterinar
                """),
        new Definition("najnovsie-vysetrenia", "Posledné vyšetrenie zvieraťa v roku", "Zobrazí posledné vyšetrenie každého zvieraťa vo vybranom roku. Pri rovnakom čase rozhoduje vyššie ID vyšetrenia.",
                List.of("ID zvieraťa", "Zviera", "Druh", "Dátum a čas", "Diagnóza", "Rizikový index"),
                Period.RANGE, """
                SELECT id_zviera, meno, druh, cas, diagnoza, riziko
                FROM (
                    SELECT z.id_zviera, z.meno, z.druh, v.datum_cas_vysetrenia cas, v.diagnoza,
                           v.detaily_stavu.vypocitaj_rizikovy_index() riziko,
                           ROW_NUMBER() OVER (PARTITION BY z.id_zviera
                               ORDER BY v.datum_cas_vysetrenia DESC, v.id_vysetrenie DESC) rn
                    FROM vysetrenie v JOIN zdravotna_karta k ON k.id_zdravotna_karta = v.id_zdravotna_karta
                    JOIN zviera z ON z.id_zviera = k.id_zviera
                    WHERE v.datum_cas_vysetrenia >= ? AND v.datum_cas_vysetrenia < ?
                )
                WHERE rn = 1
                ORDER BY cas DESC, id_zviera
                """),
        new Definition("najcastejsie-diagnozy", "Najčastejšie diagnózy podľa druhu", "Tri najčastejšie diagnózy za rok pre každý druh zvieraťa.",
                List.of("Druh", "Poradie", "Diagnóza", "Počet"),
                Period.RANGE, """
                SELECT druh, rn, diagnoza, pocet
                FROM (
                    SELECT z.druh, TRIM(v.diagnoza) diagnoza, COUNT(*) pocet,
                           ROW_NUMBER() OVER (PARTITION BY z.druh ORDER BY COUNT(*) DESC, TRIM(v.diagnoza)) rn
                    FROM vysetrenie v JOIN zdravotna_karta k ON k.id_zdravotna_karta = v.id_zdravotna_karta
                    JOIN zviera z ON z.id_zviera = k.id_zviera
                    WHERE v.datum_cas_vysetrenia >= ? AND v.datum_cas_vysetrenia < ?
                      AND TRIM(v.diagnoza) IS NOT NULL
                    GROUP BY z.druh, TRIM(v.diagnoza)
                )
                WHERE rn <= 3
                ORDER BY druh, rn
                """),
        new Definition("top-majitelia", "TOP 10 majiteľov podľa faktúr bez platby", "Súčet faktúr splatných vo vybranom roku, ku ktorým nie je zaznamenaná žiadna platba.",
                List.of("Poradie", "Majiteľ", "Faktúry", "Zvieratá", "Suma (€)", "Najstaršia splatnosť"),
                Period.RANGE, """
                SELECT rn, majitel, faktury, zvierata, suma, splatnost
                FROM (
                    SELECT ROW_NUMBER() OVER (ORDER BY SUM(f.suma_celkom) DESC, m.id_majitel) rn,
                           o.meno || ' ' || o.priezvisko majitel, COUNT(*) faktury,
                           COUNT(DISTINCT z.id_zviera) zvierata, SUM(f.suma_celkom) suma,
                           TO_CHAR(MIN(f.datum_splatnosti), 'YYYY-MM-DD') splatnost
                    FROM faktura f JOIN vysetrenie v ON v.id_vysetrenie = f.id_vysetrenie
                    JOIN zdravotna_karta k ON k.id_zdravotna_karta = v.id_zdravotna_karta
                    JOIN zviera z ON z.id_zviera = k.id_zviera
                    JOIN majitel m ON m.id_majitel = z.id_majitel
                    JOIN osoba o ON o.id_osoba = m.id_osoba
                    WHERE f.datum_splatnosti >= ? AND f.datum_splatnosti < ?
                      AND NOT EXISTS (SELECT 1 FROM platba p WHERE p.id_faktura = f.id_faktura)
                    GROUP BY m.id_majitel, o.meno, o.priezvisko
                )
                WHERE rn <= 10
                ORDER BY rn
                """),
        new Definition("mesacne-trzby", "Mesačné tržby a kĺzavý súčet", "Počet platieb a tržby za každý mesiac roka vrátane kĺzavého súčtu za tri kalendárne mesiace.",
                List.of("Mesiac", "Platby", "Tržby (€)", "Kĺzavý súčet (€)"),
                Period.START, """
                WITH parametre AS (SELECT CAST(? AS DATE) zaciatok FROM dual),
                mesiace AS (
                    SELECT ADD_MONTHS(zaciatok, LEVEL - 3) mesiac
                    FROM parametre CONNECT BY LEVEL <= 14
                ), platby AS (
                    SELECT TRUNC(p.datum_cas_platby, 'MM') mesiac, COUNT(*) pocet, SUM(p.suma) suma
                    FROM platba p CROSS JOIN parametre x
                    WHERE p.datum_cas_platby >= ADD_MONTHS(x.zaciatok, -2)
                      AND p.datum_cas_platby < ADD_MONTHS(x.zaciatok, 12)
                    GROUP BY TRUNC(p.datum_cas_platby, 'MM')
                ), prehlad AS (
                    SELECT m.mesiac, NVL(p.pocet, 0) pocet, NVL(p.suma, 0) trzby,
                           SUM(NVL(p.suma, 0)) OVER (ORDER BY m.mesiac
                               ROWS BETWEEN 2 PRECEDING AND CURRENT ROW) klzave_trzby
                    FROM mesiace m LEFT JOIN platby p ON p.mesiac = m.mesiac
                )
                SELECT TO_CHAR(p.mesiac, 'YYYY-MM'), p.pocet, p.trzby, p.klzave_trzby
                FROM prehlad p CROSS JOIN parametre x
                WHERE p.mesiac >= x.zaciatok
                ORDER BY p.mesiac
                """),
        new Definition("zvierata-podla-mesta", "Zvieratá podľa mesta a druhu", "Počet zvierat a vlastníkov podľa druhu zvieraťa a mesta z objektu adresy.",
                List.of("Mesto", "Druh", "Zvieratá", "Majitelia"),
                Period.ALL, """
                SELECT mesto, druh, COUNT(*), COUNT(DISTINCT id_majitel)
                FROM (
                    SELECT CASE m.adresa.mesto WHEN 'Zilina' THEN 'Žilina'
                               ELSE NVL(m.adresa.mesto, 'Neuvedené') END mesto,
                           CASE z.druh WHEN 'Macka' THEN 'Mačka' WHEN 'Kralik' THEN 'Králik'
                               ELSE z.druh END druh,
                           m.id_majitel
                    FROM zviera z JOIN majitel m ON m.id_majitel = z.id_majitel
                )
                GROUP BY mesto, druh
                ORDER BY 1, 2
                """),
        new Definition("vek-zvierat", "Vek zvierat podľa druhu", "Počet zvierat a minimálny, priemerný a maximálny vek v rokoch.",
                List.of("Druh", "Počet", "Minimum", "Priemer", "Maximum"),
                Period.ALL, """
                SELECT druh, COUNT(*), ROUND(MIN(vek), 2), ROUND(AVG(vek), 2), ROUND(MAX(vek), 2)
                FROM (
                    SELECT druh, MONTHS_BETWEEN(TRUNC(SYSDATE), TRUNC(datum_narodenia)) / 12 vek
                    FROM zviera
                    WHERE datum_narodenia < TRUNC(SYSDATE) + 1
                )
                GROUP BY druh
                ORDER BY druh
                """),
        new Definition("predpisy-podla-druhu", "Predpisy podľa druhu zvieraťa", "Počet predpisov so začiatkom liečby v zvolenom roku a ich priemerné trvanie. Priemer zahŕňa uzavreté intervaly vrátane prvého a posledného dňa.",
                List.of("Druh", "Predpisy", "Priemerné trvanie (dni)"),
                Period.RANGE, """
                SELECT z.druh, COUNT(*),
                       ROUND(AVG(CASE WHEN p.datum_do >= p.datum_od
                                      THEN TRUNC(p.datum_do) - TRUNC(p.datum_od) + 1 END), 2)
                FROM predpis p JOIN vysetrenie v ON v.id_vysetrenie = p.id_vysetrenie
                JOIN zdravotna_karta k ON k.id_zdravotna_karta = v.id_zdravotna_karta
                JOIN zviera z ON z.id_zviera = k.id_zviera
                WHERE p.datum_od >= ? AND p.datum_od < ?
                GROUP BY z.druh
                ORDER BY z.druh
                """),
        new Definition("prilohy", "Prílohy uložené v databáze", "Fotografie a skeny s veľkosťou v bajtoch. Obsah môžete otvoriť z prehľadu.",
                List.of("Typ", "ID", "Záznam", "Veľkosť (B)", "Súbor"),
                Period.ALL, """
                SELECT 'Fotografia', z.id_zviera, z.meno, DBMS_LOB.GETLENGTH(z.fotografia),
                       '/zvierata/' || z.id_zviera || '/foto'
                FROM zviera z WHERE DBMS_LOB.GETLENGTH(z.fotografia) > 0
                UNION ALL
                SELECT 'Sken faktúry', f.id_faktura, 'Faktúra #' || f.id_faktura, DBMS_LOB.GETLENGTH(f.scan_faktury),
                       '/faktury/' || f.id_faktura || '/scan'
                FROM faktura f WHERE DBMS_LOB.GETLENGTH(f.scan_faktury) > 0
                ORDER BY 1, 2
                """),
        new Definition("navraty", "Opakované návštevy do 30 dní", "Za každý druh počíta návštevy, ktorým predchádzala návšteva rovnakého zvieraťa o 1 až 30 kalendárnych dní skôr. Viac vyšetrení v jeden deň je jedna návšteva. Započíta aj návraty po decembrovej návšteve.",
                List.of("Druh", "Návštevy", "Návraty", "Podiel návratov (%)"),
                Period.START, """
                WITH parametre AS (SELECT CAST(? AS DATE) zaciatok FROM dual),
                dni AS (
                    SELECT DISTINCT v.id_zdravotna_karta, TRUNC(v.datum_cas_vysetrenia) den
                    FROM vysetrenie v CROSS JOIN parametre p
                    WHERE v.datum_cas_vysetrenia >= p.zaciatok - 30
                      AND v.datum_cas_vysetrenia < ADD_MONTHS(p.zaciatok, 12)
                ), navstevy AS (
                    SELECT id_zdravotna_karta, den,
                           CASE WHEN den - LAG(den) OVER (PARTITION BY id_zdravotna_karta ORDER BY den)
                                     <= 30 THEN 1 ELSE 0 END navrat
                    FROM dni
                )
                SELECT z.druh, COUNT(*), SUM(n.navrat), ROUND(100 * AVG(n.navrat), 2)
                FROM navstevy n JOIN zdravotna_karta k ON k.id_zdravotna_karta = n.id_zdravotna_karta
                JOIN zviera z ON z.id_zviera = k.id_zviera CROSS JOIN parametre p
                WHERE n.den >= p.zaciatok
                GROUP BY z.druh ORDER BY z.druh
                """),
        new Definition("sposoby-platby", "Tržby podľa spôsobu platby", "Počet platieb, ich suma a podiel na celoročných tržbách. Pri nulových tržbách sa podiel neuvádza.",
                List.of("Spôsob platby", "Platby", "Tržby (€)", "Podiel (%)"),
                Period.RANGE, """
                SELECT NVL(TRIM(sposob_platby), 'Neuvedené'), COUNT(*), SUM(suma),
                       ROUND(100 * SUM(suma) / NULLIF(SUM(SUM(suma)) OVER (), 0), 2)
                FROM platba
                WHERE datum_cas_platby >= ? AND datum_cas_platby < ?
                GROUP BY NVL(TRIM(sposob_platby), 'Neuvedené')
                ORDER BY 3 DESC, 1
                """),
        new Definition("vytazenost-podla-hodin", "Vyťaženosť ambulancie podľa hodín", "Hodiny s vyšetreniami za zvolený rok zoradené podľa počtu vyšetrení. Hodina 09:00 zahŕňa celý interval do 10:00 bez jeho konca.",
                List.of("Poradie", "Od", "Vyšetrenia", "Rôzne zvieratá", "Aktívne dni"),
                Period.RANGE, """
                SELECT DENSE_RANK() OVER (ORDER BY COUNT(*) DESC),
                       TO_CHAR(datum_cas_vysetrenia, 'HH24') || ':00', COUNT(*),
                       COUNT(DISTINCT id_zdravotna_karta), COUNT(DISTINCT TRUNC(datum_cas_vysetrenia))
                FROM vysetrenie
                WHERE datum_cas_vysetrenia >= ? AND datum_cas_vysetrenia < ?
                GROUP BY TO_CHAR(datum_cas_vysetrenia, 'HH24')
                ORDER BY 1, 2
                """)
    );

    private final JdbcTemplate jdbc;

    public StatisticalReports(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Definition> definitions() {
        return REPORTS;
    }

    public List<List<Object>> run(Definition report, int year, Long offset) {
        Date start = Date.valueOf(LocalDate.of(year, 1, 1));
        Object[] parameters = switch (report.period()) {
            case ALL -> new Object[0];
            case START -> new Object[] {start};
            case RANGE -> new Object[] {start, Date.valueOf(start.toLocalDate().plusYears(1))};
        };
        String sql = report.sql() + " FETCH FIRST 50 ROWS ONLY";
        if (offset != null) {
            sql = report.sql() + " OFFSET ? ROWS FETCH NEXT 51 ROWS ONLY";
            parameters = Arrays.copyOf(parameters, parameters.length + 1);
            parameters[parameters.length - 1] = offset;
        }
        return jdbc.query(sql, (rs, rowNum) -> {
            List<Object> values = new ArrayList<>();
            for (int i = 1; i <= report.columns().size(); i++) {
                values.add(rs.getObject(i));
            }
            return values;
        }, parameters);
    }
}
