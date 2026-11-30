package dev.gutubir.radar.vaga;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import javax.sql.DataSource;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
public class VagaRepository {

    private static final String SEP = "|";

    /** Outro site em que a mesma vaga apareceu. */
    public record OutroSite(String fonte, String url) {}

    /** Mudança de etapa da candidatura, com a data. */
    public record Etapa(Status status, Instant quando) {}

    /** Aviso mandado ao celular sobre uma candidatura: "retorno" (lembrete) ou "silenciar" (não lembrar mais). */
    public record Lembrete(String tipo, Instant quando) {}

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
        jdbc.sql("""
                CREATE TABLE IF NOT EXISTS etapa (
                  vaga_id TEXT NOT NULL,
                  status TEXT NOT NULL,
                  quando INTEGER NOT NULL
                )""").update();
        List<String> colunas = jdbc.sql("SELECT name FROM pragma_table_info('vaga')").query(String.class).list();
        if (!colunas.contains("chave")) {
            jdbc.sql("ALTER TABLE vaga ADD COLUMN chave TEXT").update();
        }
        if (!colunas.contains("tambem_em")) {
            jdbc.sql("ALTER TABLE vaga ADD COLUMN tambem_em TEXT").update();
        }
        if (!colunas.contains("conferida_em")) {
            jdbc.sql("ALTER TABLE vaga ADD COLUMN conferida_em INTEGER").update();
        }
        jdbc.sql("""
                CREATE TABLE IF NOT EXISTS lembrete (
                  vaga_id TEXT NOT NULL,
                  tipo TEXT NOT NULL,
                  quando INTEGER NOT NULL
                )""").update();
        juntarRepetidasAntigas();
    }

    /**
     * @return true se a vaga era nova e foi gravada. A mesma vaga vinda de outro site não é gravada de novo:
     *     o link fica guardado na que já existe.
     */
    public boolean salvarSeNova(Vaga v) {
        if (buscar(v.id()).isPresent()) {
            return false;
        }
        Optional<Vaga> outra = parecida(v);
        if (outra.isPresent()) {
            adicionarOutroSite(outra.get().id(), v.fonte(), v.url());
            return false;
        }
        int n = jdbc.sql("""
                INSERT OR IGNORE INTO vaga (id, fonte, titulo, empresa, cidade, uf, modelo, url, descricao,
                  publicada_em, coletada_em, obrigatorias, desejaveis, faixa, faltando, status, chave)
                VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)""")
                .params(v.id(), v.fonte(), v.titulo(), v.empresa(), v.cidade(), v.uf(), v.modelo(), v.url(),
                        v.descricao(), millis(v.publicadaEm()), millis(v.coletadaEm()), juntar(v.obrigatorias()),
                        juntar(v.desejaveis()), v.faixa() == null ? null : v.faixa().name(), juntar(v.faltando()),
                        v.status().name(), chaveOuVazia(v))
                .update();
        return n > 0;
    }

    public void atualizar(Vaga v) {
        jdbc.sql("""
                UPDATE vaga SET titulo=?, empresa=?, cidade=?, uf=?, modelo=?, descricao=?, obrigatorias=?,
                  desejaveis=?, faixa=?, faltando=?, status=?, chave=? WHERE id=?""")
                .params(v.titulo(), v.empresa(), v.cidade(), v.uf(), v.modelo(), v.descricao(),
                        juntar(v.obrigatorias()), juntar(v.desejaveis()), v.faixa() == null ? null : v.faixa().name(),
                        juntar(v.faltando()), v.status().name(), chaveOuVazia(v), v.id())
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

    /** Outra vaga já gravada com a mesma empresa e cargo (veio de outro site). */
    public Optional<Vaga> parecida(Vaga v) {
        String chave = ChaveVaga.de(v.empresa(), v.titulo());
        if (chave == null) {
            return Optional.empty();
        }
        return jdbc.sql("SELECT * FROM vaga WHERE chave=? AND id<>? ORDER BY coletada_em LIMIT 1")
                .params(chave, v.id()).query(this::mapear).optional();
    }

    /** Os outros sites onde cada vaga apareceu, por id da vaga. */
    public Map<String, List<OutroSite>> outrosSites() {
        Map<String, List<OutroSite>> out = new HashMap<>();
        jdbc.sql("SELECT id, tambem_em FROM vaga WHERE tambem_em IS NOT NULL AND tambem_em <> ''")
                .query((rs, i) -> {
                    out.put(rs.getString("id"), lerOutrosSites(rs.getString("tambem_em")));
                    return 0;
                }).list();
        return out;
    }

    /** Registra a mudança de etapa com a data, para a linha do tempo da candidatura. */
    public void registrarEtapa(String id, Status status, Instant quando) {
        jdbc.sql("INSERT INTO etapa (vaga_id, status, quando) VALUES (?,?,?)")
                .params(id, status.name(), quando.toEpochMilli()).update();
    }

    public List<Etapa> etapas(String id) {
        return jdbc.sql("SELECT status, quando FROM etapa WHERE vaga_id=? ORDER BY quando").param(id)
                .query((rs, i) -> new Etapa(Status.valueOf(rs.getString("status")),
                        Instant.ofEpochMilli(rs.getLong("quando"))))
                .list();
    }

    /** Desfaz a última mudança de etapa (botão "Desfazer" do Telegram): a linha do tempo fica como antes. */
    public void apagarUltimaEtapa(String id) {
        jdbc.sql("""
                DELETE FROM etapa WHERE rowid = (SELECT rowid FROM etapa WHERE vaga_id=? ORDER BY quando DESC LIMIT 1)""")
                .param(id).update();
    }

    public void registrarLembrete(String id, String tipo, Instant quando) {
        jdbc.sql("INSERT INTO lembrete (vaga_id, tipo, quando) VALUES (?,?,?)")
                .params(id, tipo, quando.toEpochMilli()).update();
    }

    public List<Lembrete> lembretes(String id) {
        return jdbc.sql("SELECT tipo, quando FROM lembrete WHERE vaga_id=? ORDER BY quando").param(id)
                .query((rs, i) -> new Lembrete(rs.getString("tipo"), Instant.ofEpochMilli(rs.getLong("quando"))))
                .list();
    }

    /**
     * Vagas ainda não candidatadas (Nova ou Preparada) não conferidas desde {@code antesDe}: as nunca conferidas
     * primeiro, depois as conferidas há mais tempo.
     */
    public List<Vaga> paraConferir(Instant antesDe, int limite) {
        return jdbc.sql("""
                SELECT * FROM vaga WHERE status IN ('NOVA','PREPARADA') AND (conferida_em IS NULL OR conferida_em < ?)
                ORDER BY COALESCE(conferida_em, 0), coletada_em LIMIT ?""")
                .params(antesDe.toEpochMilli(), limite).query(this::mapear).list();
    }

    public void marcarConferida(String id, Instant quando) {
        jdbc.sql("UPDATE vaga SET conferida_em=? WHERE id=?").params(quando.toEpochMilli(), id).update();
    }

    /** Quando cada vaga mudou de etapa pela última vez. */
    public Map<String, Instant> ultimaMudancaDeEtapa() {
        Map<String, Instant> out = new HashMap<>();
        jdbc.sql("SELECT vaga_id, MAX(quando) AS q FROM etapa GROUP BY vaga_id").query((rs, i) -> {
            out.put(rs.getString("vaga_id"), Instant.ofEpochMilli(rs.getLong("q")));
            return 0;
        }).list();
        return out;
    }

    /** Muda quando chega vaga nova ou alguma muda de etapa: a tela compara e se atualiza sozinha. */
    public String versao() {
        return jdbc.sql("""
                SELECT (SELECT COUNT(*) FROM vaga) || '-' || (SELECT COALESCE(MAX(coletada_em), 0) FROM vaga)
                  || '-' || (SELECT COUNT(*) FROM etapa)""").query(String.class).single();
    }

    /**
     * Vagas gravadas antes de existir a chave: calcula a chave e junta as repetidas que você ainda não mexeu
     * (situação "Nova"). Fica a que você já mexeu, ou a encontrada primeiro.
     */
    void juntarRepetidasAntigas() {
        jdbc.sql("SELECT * FROM vaga WHERE chave IS NULL").query(this::mapear).list()
                .forEach(v -> jdbc.sql("UPDATE vaga SET chave=? WHERE id=?").params(chaveOuVazia(v), v.id()).update());
        List<String> repetidas = jdbc.sql(
                "SELECT chave FROM vaga WHERE chave <> '' GROUP BY chave HAVING COUNT(*) > 1").query(String.class)
                .list();
        for (String chave : repetidas) {
            List<Vaga> grupo = jdbc.sql("SELECT * FROM vaga WHERE chave=? ORDER BY coletada_em").param(chave)
                    .query(this::mapear).list();
            Vaga fica = grupo.stream().filter(v -> v.status() != Status.NOVA).findFirst().orElse(grupo.get(0));
            for (Vaga v : grupo) {
                if (!v.id().equals(fica.id()) && v.status() == Status.NOVA) {
                    adicionarOutroSite(fica.id(), v.fonte(), v.url());
                    jdbc.sql("DELETE FROM vaga WHERE id=?").param(v.id()).update();
                }
            }
        }
    }

    private void adicionarOutroSite(String id, String fonte, String url) {
        String atual = jdbc.sql("SELECT COALESCE(tambem_em, '') FROM vaga WHERE id=?").param(id).query(String.class)
                .single();
        String propria = jdbc.sql("SELECT url FROM vaga WHERE id=?").param(id).query(String.class).single();
        if (url == null || url.equals(propria) || atual.contains(url)) {
            return;
        }
        String linha = fonte + " " + url;
        jdbc.sql("UPDATE vaga SET tambem_em=? WHERE id=?").params(atual.isBlank() ? linha : atual + "\n" + linha, id)
                .update();
    }

    private static List<OutroSite> lerOutrosSites(String texto) {
        return Arrays.stream(texto.split("\n")).map(String::strip).filter(x -> x.contains(" "))
                .map(x -> new OutroSite(x.substring(0, x.indexOf(' ')), x.substring(x.indexOf(' ') + 1)))
                .toList();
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

    private static String chaveOuVazia(Vaga v) {
        String c = ChaveVaga.de(v.empresa(), v.titulo());
        return c == null ? "" : c;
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
