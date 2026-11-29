package sk.uniza.veterina.repository;

import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class LiekRepository {
    private final JdbcTemplate jdbc;

    public LiekRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<String> search(String term) {
        return jdbc.queryForList("""
                SELECT nazov_lieku
                FROM HODAS28.liek@liek_obelix_link
                WHERE INSTR(
                    TRANSLATE(UPPER(nazov_lieku), 'ÁÄČĎÉÍĹĽŇÓÔŔŠŤÚÝŽ', 'AACDEILLNOORSTUYZ'),
                    TRANSLATE(UPPER(?), 'ÁÄČĎÉÍĹĽŇÓÔŔŠŤÚÝŽ', 'AACDEILLNOORSTUYZ')
                ) > 0
                ORDER BY nazov_lieku, id_liek
                FETCH FIRST 20 ROWS ONLY
                """, String.class, term);
    }
}
