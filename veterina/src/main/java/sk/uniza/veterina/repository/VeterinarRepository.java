package sk.uniza.veterina.repository;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import sk.uniza.veterina.model.Veterinar;

import java.util.List;

@Repository
public class VeterinarRepository {
    private final JdbcTemplate jdbc;
    public VeterinarRepository(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static final String BASE = """
        SELECT v.id_veterinar, v.id_osoba, o.meno || ' ' || o.priezvisko osoba, v.specializacia
        FROM veterinar v JOIN osoba o ON o.id_osoba=v.id_osoba
        """;

    public List<Veterinar> findPage(long offset) {
        return jdbc.query(BASE + " ORDER BY v.id_veterinar OFFSET ? ROWS FETCH NEXT 51 ROWS ONLY", (rs, n) -> new Veterinar(rs.getLong("id_veterinar"), rs.getLong("id_osoba"), rs.getString("osoba"), rs.getString("specializacia")), offset);
    }
    public Veterinar findById(Long id) {
        return jdbc.queryForObject(BASE + " WHERE v.id_veterinar=?", (rs, n) -> new Veterinar(rs.getLong("id_veterinar"), rs.getLong("id_osoba"), rs.getString("osoba"), rs.getString("specializacia")), id);
    }
    public void insert(Long idOsoba, String specializacia) {
        jdbc.update("INSERT INTO veterinar (id_osoba, specializacia) VALUES (?,?)", idOsoba, specializacia);
    }
    public void update(Long id, Long idOsoba, String specializacia) {
        jdbc.update("UPDATE veterinar SET id_osoba=?, specializacia=? WHERE id_veterinar=?", idOsoba, specializacia, id);
    }
    public void delete(Long id) { jdbc.update("DELETE FROM veterinar WHERE id_veterinar=?", id); }
}
