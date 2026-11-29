package sk.uniza.veterina.repository;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import sk.uniza.veterina.model.OptionItem;

@Repository
public class LookupRepository {
    public enum Kind {
        OSOBY("""
                SELECT id_osoba id, meno || ' ' || priezvisko label FROM osoba
                """),
        MAJITELIA("""
                SELECT m.id_majitel id, o.meno || ' ' || o.priezvisko || ' – ' || m.adresa.mesto label
                FROM majitel m JOIN osoba o ON o.id_osoba = m.id_osoba
                """),
        ZVIERATA("""
                SELECT z.id_zviera id, z.meno || ' (' || z.druh || ') – ' || o.meno || ' ' || o.priezvisko label
                FROM zviera z JOIN majitel m ON m.id_majitel = z.id_majitel
                JOIN osoba o ON o.id_osoba = m.id_osoba
                """),
        KARTY("""
                SELECT k.id_zdravotna_karta id, z.meno || ' (' || z.druh || ') – ' || o.meno || ' ' || o.priezvisko label
                FROM zdravotna_karta k JOIN zviera z ON z.id_zviera = k.id_zviera
                JOIN majitel m ON m.id_majitel = z.id_majitel
                JOIN osoba o ON o.id_osoba = m.id_osoba
                """),
        VETERINARI("""
                SELECT v.id_veterinar id, o.meno || ' ' || o.priezvisko || ' – ' || v.specializacia label
                FROM veterinar v JOIN osoba o ON o.id_osoba = v.id_osoba
                """),
        VYSETRENIA("""
                SELECT v.id_vysetrenie id, z.meno || ' – ' ||
                       TO_CHAR(v.datum_cas_vysetrenia, 'YYYY-MM-DD HH24:MI') || ' – ' ||
                       o.meno || ' ' || o.priezvisko label
                FROM vysetrenie v JOIN zdravotna_karta k ON k.id_zdravotna_karta = v.id_zdravotna_karta
                JOIN zviera z ON z.id_zviera = k.id_zviera
                JOIN majitel m ON m.id_majitel = z.id_majitel
                JOIN osoba o ON o.id_osoba = m.id_osoba
                """),
        FAKTURY("""
                SELECT f.id_faktura id, z.meno || ' – ' || o.meno || ' ' || o.priezvisko ||
                       ' – ' || TO_CHAR(f.datum_vystavenia, 'YYYY-MM-DD') || ' – ' ||
                       TO_CHAR(f.suma_celkom, 'FM99999990D00') || ' EUR' label
                FROM faktura f JOIN vysetrenie v ON v.id_vysetrenie = f.id_vysetrenie
                JOIN zdravotna_karta k ON k.id_zdravotna_karta = v.id_zdravotna_karta
                JOIN zviera z ON z.id_zviera = k.id_zviera
                JOIN majitel m ON m.id_majitel = z.id_majitel
                JOIN osoba o ON o.id_osoba = m.id_osoba
                """);

        private final String sql;

        Kind(String sql) {
            this.sql = sql;
        }
    }

    private static final String ACCENTS = "'ÁÄČĎÉÍĹĽŇÓÔŔŠŤÚÝŽ', 'AACDEILLNOORSTUYZ'";
    private final JdbcTemplate jdbc;

    public LookupRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<OptionItem> search(Kind kind, String term) {
        String query = term.strip();
        String sql = "SELECT id, label FROM (" + kind.sql + ")";
        Object[] bind = {};
        if (query.matches("#?[0-9]+")) {
            String number = query.replaceFirst("^#", "").replaceFirst("^0+(?!$)", "");
            if (number.length() > 18) {
                return List.of();
            }
            sql += " WHERE id = ?";
            bind = new Object[] {Long.parseLong(number)};
        } else if (!query.isEmpty()) {
            sql += " WHERE INSTR(TRANSLATE(UPPER(label), " + ACCENTS
                    + "), TRANSLATE(UPPER(?), " + ACCENTS + ")) > 0";
            bind = new Object[] {query};
        }
        return jdbc.query(sql + " ORDER BY id DESC FETCH FIRST 20 ROWS ONLY",
                (rs, row) -> new OptionItem(rs.getLong("id"), "#" + rs.getLong("id") + " – " + rs.getString("label")),
                bind);
    }
}
