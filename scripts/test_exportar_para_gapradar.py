"""Testes do exportador SQLite -> GapRadar. Rodar: python -m unittest scripts/test_exportar_para_gapradar.py -v

O .sql gerado é executado de verdade num SQLite em memória com os dois schemas do destino (coleta e app) ligados
com ATTACH, então o teste pega erro de aspas, de coluna e de repetição sem precisar do Postgres.
"""
import sqlite3
import sys
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))
import exportar_para_gapradar as exp  # noqa: E402

ORIGEM = """
CREATE TABLE vaga (id TEXT PRIMARY KEY, fonte TEXT NOT NULL, titulo TEXT NOT NULL, empresa TEXT, cidade TEXT,
  uf TEXT, modelo TEXT, url TEXT NOT NULL, descricao TEXT, publicada_em INTEGER, coletada_em INTEGER NOT NULL,
  obrigatorias TEXT, desejaveis TEXT, faixa TEXT, faltando TEXT, status TEXT NOT NULL, chave TEXT, tambem_em TEXT,
  conferida_em INTEGER);
CREATE TABLE etapa (vaga_id TEXT NOT NULL, status TEXT NOT NULL, quando INTEGER NOT NULL);
CREATE TABLE lembrete (vaga_id TEXT NOT NULL, tipo TEXT NOT NULL, quando INTEGER NOT NULL);
"""

DESTINO_COLETA = """
CREATE TABLE vaga (id TEXT PRIMARY KEY, fonte TEXT NOT NULL, titulo TEXT NOT NULL, empresa TEXT, cidade TEXT,
  uf TEXT, modelo TEXT, url TEXT NOT NULL, descricao TEXT, publicada_em BIGINT, coletada_em BIGINT NOT NULL,
  obrigatorias TEXT, desejaveis TEXT, segmento TEXT NOT NULL, chave TEXT, tambem_em TEXT,
  aberta BOOLEAN NOT NULL DEFAULT TRUE, encerrada_em BIGINT, conferida_em BIGINT);
CREATE TABLE requisito (vaga_id TEXT NOT NULL, skill TEXT NOT NULL, tipo TEXT NOT NULL, segmento TEXT NOT NULL,
  visto_em BIGINT NOT NULL, encerrada_em BIGINT, PRIMARY KEY (vaga_id, skill, tipo));
"""

DESTINO_APP = """
CREATE TABLE vaga_situacao (vaga_id TEXT PRIMARY KEY, status TEXT NOT NULL, atualizado_em BIGINT NOT NULL);
CREATE TABLE etapa (vaga_id TEXT NOT NULL, status TEXT NOT NULL, quando BIGINT NOT NULL);
CREATE TABLE lembrete (vaga_id TEXT NOT NULL, tipo TEXT NOT NULL, quando BIGINT NOT NULL);
"""


def vaga(id, titulo="Dev Java", status="NOVA", **extra):
    base = dict(id=id, fonte="gupy", titulo=titulo, empresa="Acme", cidade="Florianópolis", uf="SC", modelo="remoto",
                url=f"https://x/{id}", descricao="", publicada_em=1000, coletada_em=2000, obrigatorias="Java|SQL",
                desejaveis="Docker", faixa="COMBINA", faltando="Kafka", status=status, chave=f"acme|{id}",
                tambem_em=None, conferida_em=3000)
    base.update(extra)
    return base


def banco_origem(vagas, etapas=(), lembretes=()):
    c = sqlite3.connect(":memory:")
    c.executescript(ORIGEM)
    for v in vagas:
        c.execute(f"INSERT INTO vaga ({','.join(v)}) VALUES ({','.join('?' * len(v))})", list(v.values()))
    c.executemany("INSERT INTO etapa VALUES (?,?,?)", etapas)
    c.executemany("INSERT INTO lembrete VALUES (?,?,?)", lembretes)
    return c


def banco_destino():
    d = sqlite3.connect(":memory:")
    d.execute("ATTACH ':memory:' AS coleta")
    d.execute("ATTACH ':memory:' AS app")
    for sql, esquema in ((DESTINO_COLETA, "coleta"), (DESTINO_APP, "app")):
        for comando in sql.strip().split(";\n"):
            if comando.strip():
                d.execute(comando.replace("CREATE TABLE ", f"CREATE TABLE {esquema}."))
    return d


def aplicar(destino, sql):
    destino.executescript(sql)


class SegmentoTest(unittest.TestCase):
    def test_titulo_decide(self):
        casos = {
            "Analista DevOps Pleno": "DEVOPS",
            "Cientista de Dados Jr": "DADOS",
            "Analista de QA": "QA",
            "Analista de Suporte N1": "INFRA",
            "Desenvolvedor Full Stack": "PROGRAMACAO",
            "Dev Java Júnior": "PROGRAMACAO",
            "Gerente de Vendas": "OUTRO",
        }
        for titulo, esperado in casos.items():
            with self.subTest(titulo):
                self.assertEqual(esperado, exp.classificar_segmento(titulo, ""))

    def test_descricao_desempata_quando_titulo_nao_diz(self):
        self.assertEqual("DEVOPS", exp.classificar_segmento("Pessoa Analista", "Usamos Terraform e CI/CD no dia a dia"))

    def test_sem_nada_vira_outro(self):
        self.assertEqual("OUTRO", exp.classificar_segmento(None, None))


class GerarSqlTest(unittest.TestCase):
    def gerar_e_aplicar(self, origem):
        destino = banco_destino()
        sql = exp.gerar_sql(origem)
        aplicar(destino, sql)
        return destino, sql

    def test_copia_vaga_com_segmento_e_sem_faixa_nem_faltando(self):
        destino, _ = self.gerar_e_aplicar(banco_origem([vaga("a", "Analista DevOps")]))
        linha = destino.execute(
            "SELECT id, segmento, aberta, encerrada_em, conferida_em, chave, publicada_em, coletada_em "
            "FROM coleta.vaga").fetchall()
        self.assertEqual([("a", "DEVOPS", 1, None, 3000, "acme|a", 1000, 2000)], linha)

    def test_vaga_encerrada_fica_fechada_com_data(self):
        destino, _ = self.gerar_e_aplicar(banco_origem([vaga("a", status="ENCERRADA", conferida_em=5000)]))
        self.assertEqual((0, 5000), destino.execute("SELECT aberta, encerrada_em FROM coleta.vaga").fetchone())

    def test_encerrada_sem_conferida_usa_coletada(self):
        destino, _ = self.gerar_e_aplicar(banco_origem([vaga("a", status="ENCERRADA", conferida_em=None)]))
        self.assertEqual(2000, destino.execute("SELECT encerrada_em FROM coleta.vaga").fetchone()[0])

    def test_situacao_so_para_quem_saiu_de_nova(self):
        origem = banco_origem(
            [vaga("a", status="NOVA"), vaga("b", status="CANDIDATADO"), vaga("c", status="DESCARTADA"),
             vaga("d", status="ENCERRADA")],
            etapas=[("b", "PREPARADA", 100), ("b", "CANDIDATADO", 900)])
        destino, _ = self.gerar_e_aplicar(origem)
        situacoes = dict((v, (s, q)) for v, s, q in destino.execute("SELECT * FROM app.vaga_situacao"))
        self.assertEqual({"b", "c", "d"}, set(situacoes))
        self.assertEqual(("CANDIDATADO", 900), situacoes["b"])  # data da última etapa
        self.assertEqual(("DESCARTADA", 3000), situacoes["c"])  # sem etapa: usa conferida_em

    def test_copia_etapas_e_lembretes(self):
        origem = banco_origem([vaga("a", status="CANDIDATADO")],
                              etapas=[("a", "CANDIDATADO", 10), ("a", "ENTREVISTA", 20)],
                              lembretes=[("a", "retorno", 30)])
        destino, _ = self.gerar_e_aplicar(origem)
        self.assertEqual([("a", "CANDIDATADO", 10), ("a", "ENTREVISTA", 20)],
                         destino.execute("SELECT * FROM app.etapa ORDER BY quando").fetchall())
        self.assertEqual([("a", "retorno", 30)], destino.execute("SELECT * FROM app.lembrete").fetchall())

    def test_requisitos_arquivados_por_tipo(self):
        destino, _ = self.gerar_e_aplicar(banco_origem([vaga("a", "Dev Java")]))
        linhas = destino.execute(
            "SELECT skill, tipo, segmento, visto_em, encerrada_em FROM coleta.requisito ORDER BY tipo, skill"
        ).fetchall()
        self.assertEqual([("Docker", "DESEJAVEL", "PROGRAMACAO", 2000, None),
                          ("Java", "OBRIGATORIA", "PROGRAMACAO", 2000, None),
                          ("SQL", "OBRIGATORIA", "PROGRAMACAO", 2000, None)], linhas)

    def test_requisito_de_vaga_encerrada_leva_a_data_de_fim(self):
        destino, _ = self.gerar_e_aplicar(banco_origem([vaga("a", status="ENCERRADA", conferida_em=7000)]))
        fins = {r[0] for r in destino.execute("SELECT encerrada_em FROM coleta.requisito")}
        self.assertEqual({7000}, fins)

    def test_aspas_e_texto_estranho_passam(self):
        titulo = "Dev 'Sênior' \"Java\"; DROP TABLE vaga; --"
        destino, _ = self.gerar_e_aplicar(banco_origem([vaga("a", titulo, descricao="linha1\nlinha2 d'agua")]))
        self.assertEqual((titulo, "linha1\nlinha2 d'agua"),
                         destino.execute("SELECT titulo, descricao FROM coleta.vaga").fetchone())

    def test_nulos_viram_null(self):
        destino, _ = self.gerar_e_aplicar(banco_origem([vaga("a", empresa=None, publicada_em=None, tambem_em=None)]))
        self.assertEqual((None, None, None),
                         destino.execute("SELECT empresa, publicada_em, tambem_em FROM coleta.vaga").fetchone())

    def test_rodar_duas_vezes_nao_duplica(self):
        origem = banco_origem([vaga("a", status="CANDIDATADO")], etapas=[("a", "CANDIDATADO", 10)],
                              lembretes=[("a", "retorno", 30)])
        destino = banco_destino()
        sql = exp.gerar_sql(origem)
        aplicar(destino, sql)
        aplicar(destino, sql)
        for tabela in ("coleta.vaga", "coleta.requisito", "app.vaga_situacao", "app.etapa", "app.lembrete"):
            with self.subTest(tabela):
                antes = destino.execute(f"SELECT count(*) FROM {tabela}").fetchone()[0]
                self.assertGreater(antes, 0)
        self.assertEqual(1, destino.execute("SELECT count(*) FROM coleta.vaga").fetchone()[0])
        self.assertEqual(1, destino.execute("SELECT count(*) FROM app.etapa").fetchone()[0])
        self.assertEqual(1, destino.execute("SELECT count(*) FROM app.lembrete").fetchone()[0])

    def test_nao_sobrescreve_vaga_que_o_collector_ja_tem(self):
        destino = banco_destino()
        destino.execute("INSERT INTO coleta.vaga (id,fonte,titulo,url,coletada_em,segmento) "
                        "VALUES ('a','gupy','Titulo do collector','u',1,'QA')")
        aplicar(destino, exp.gerar_sql(banco_origem([vaga("a", "Dev Java")])))
        self.assertEqual("Titulo do collector", destino.execute("SELECT titulo FROM coleta.vaga").fetchone()[0])

    def test_sql_vem_dentro_de_transacao(self):
        sql = exp.gerar_sql(banco_origem([vaga("a")]))
        self.assertTrue(sql.lstrip().startswith("--"))
        self.assertIn("BEGIN;", sql)
        self.assertTrue(sql.rstrip().endswith("COMMIT;"))

    def test_resumo_conta_o_que_foi_exportado(self):
        origem = banco_origem([vaga("a", status="CANDIDATADO"), vaga("b")],
                              etapas=[("a", "CANDIDATADO", 10)], lembretes=[("a", "retorno", 30)])
        r = exp.resumir(origem)
        self.assertEqual({"vaga": 2, "requisito": 6, "vaga_situacao": 1, "etapa": 1, "lembrete": 1}, r)


if __name__ == "__main__":
    unittest.main()
