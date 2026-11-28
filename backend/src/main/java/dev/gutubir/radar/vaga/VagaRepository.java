package dev.gutubir.radar.vaga;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class VagaRepository {

    private static final String SEP = "|";

    private final JdbcClient jdbc;

    public VagaRepository(DataSource dataSource) {
        this.jdbc = JdbcClient.create(dataSource);
        jdbc.sql("""
                CREATE TABLE IF NOT EXISTS vaga (
                  id TEXT PRIMARY KEY,
                  fonte TEXT NOT NULL,
                  titulo TEXT NOT NULL,
                  empresa TEXT,
                  cidade TEXT,
                  uf TEXT,
                  modelo TEXT,
                  url TEXT NOT NULL,
                  descricao TEXT,
                  publicada_em INTEGER,
                  coletada_em INTEGER NOT NULL,
                  obrigatorias TEXT,
                  desejaveis TEXT,
                  faixa TEXT,
                  faltando TEXT,
                  status TEXT NOT NULL
                )""").update();
    }

    /** @return true se a vaga era nova e foi gravada. */
    public boolean salvarSeNova(Vaga v) {
        int n = jdbc.sql("""
                INSERT OR IGNORE INTO vaga (id, fonte, titulo, empresa, cidade, uf, modelo, url, descricao,
                  publicada_em, coletada_em, obrigatorias, desejaveis, faixa, faltando, status)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""")
                .params(v.id(), v.fonte(), v.titulo(), v.empresa(), v.cidade(), v.uf(), v.modelo(), v.url(),
                        v.descricao(), millis(v.publicadaEm()), millis(v.coletadaEm()), juntar(v.obrigatorias()),
                        juntar(v.desejaveis()), v.faixa() == null ? null : v.faixa().name(), juntar(v.faltando()),
                        v.status().name())
                .update();
        return n > 0;
    }

    public void atualizar(Vaga v) {
        jdbc.sql("""
                UPDATE vaga SET titulo=?, empresa=?, cidade=?, uf=?, modelo=?, descricao=?, obrigatorias=?,
                  desejaveis=?, faixa=?, faltando=?, status=? WHERE id=?""")
                .params(v.titulo(), v.empresa(), v.cidade(), v.uf(), v.modelo(), v.descricao(),
                        juntar(v.obrigatorias()), juntar(v.desejaveis()), v.faixa() == null ? null : v.faixa().name(),
                        juntar(v.faltando()), v.status().name(), v.id())
                .update();
    }

    public Optional<Vaga> buscar(String id) {
        return jdbc.sql("SELECT * FROM vaga WHERE id=?").param(id).query(this::mapear).optional();
    }

    /** Mais recentes primeiro. */
    public List<Vaga> listar() {
        return jdbc.sql("SELECT * FROM vaga ORDER BY coletada_em DESC, publicada_em DESC").query(this::mapear).list();
    }

    public List<Vaga> coletadasEntre(Instant inicio, Instant fim) {
        return jdbc.sql("SELECT * FROM vaga WHERE coletada_em >= ? AND coletada_em < ? ORDER BY coletada_em")
                .params(inicio.toEpochMilli(), fim.toEpochMilli()).query(this::mapear).list();
    }

    private Vaga mapear(ResultSet rs, int i) throws SQLException {
        long pub = rs.getLong("publicada_em");
        boolean pubNull = rs.wasNull();
        String faixa = rs.getString("faixa");
        return new Vaga(rs.getString("id"), rs.getString("fonte"), rs.getString("titulo"), rs.getString("empresa"),
                rs.getString("cidade"), rs.getString("uf"), rs.getString("modelo"), rs.getString("url"),
                rs.getString("descricao"), pubNull ? null : Instant.ofEpochMilli(pub),
                Instant.ofEpochMilli(rs.getLong("coletada_em")), separar(rs.getString("obrigatorias")),
                separar(rs.getString("desejaveis")), faixa == null ? null : Faixa.valueOf(faixa),
                separar(rs.getString("faltando")), Status.valueOf(rs.getString("status")));
    }

    private static Long millis(Instant i) {
        return i == null ? null : i.toEpochMilli();
    }

    private static String juntar(List<String> l) {
        return String.join(SEP, l);
    }

    private static List<String> separar(String s) {
        if (s == null || s.isBlank()) {
            return List.of();
        }
        return Arrays.asList(s.split("\\" + SEP));
    }
}
