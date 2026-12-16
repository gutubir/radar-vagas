"""Exporta os dados do SQLite antigo (dados/radar.db) para um .sql que o Diego aplica no Postgres do GapRadar.

Uso (na raiz do repo):
    python scripts/exportar_para_gapradar.py
    python scripts/exportar_para_gapradar.py --db dados/radar.db --saida dados/exportar-gapradar.sql

O que vai para onde:
    vaga      -> coleta.vaga       (ganha segmento, aberta e encerrada_em; faixa e faltando ficam de fora,
                                    porque o GapRadar recalcula o match por pessoa)
    vaga      -> coleta.requisito  (obrigatorias e desejaveis, um registro por skill, como a migração V3 do collector)
    vaga      -> app.vaga_situacao (só quem já saiu de NOVA; sem linha a vaga é NOVA)
    etapa     -> app.etapa
    lembrete  -> app.lembrete

O .sql pode ser aplicado mais de uma vez sem duplicar nada e não sobrescreve vaga que o collector já tem.
O arquivo tem dados pessoais (vagas, candidaturas): fica em dados/, que o Git ignora. Não suba no repositório.
O banco é aberto só para leitura.
"""
import argparse
import re
import sqlite3
import sys
import unicodedata
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent

# --- Segmento: porta do SegmentoClassifier do gap-radar-collector (segmentos v2) -----------------------------------


def _regex(*termos):
    return re.compile(r"(?<![a-z0-9])(?:" + "|".join(termos) + r")(?![a-z0-9])")


_TITULO = {
    "DEVOPS": _regex(r"dev ?ops", r"dev ?sec ?ops", "sre", "site reliability", "platform", "plataforma", r"ci ?cd",
                     "observabilidade", "observability"),
    "DADOS": _regex("dados", "data", "bi", "analytics", "etl", r"cientista\w*", "machine learning", "ml", "dataviz",
                    "business intelligence", "big data"),
    "QA": _regex("qa", r"q ?a", r"tests?\w*", "testing", "quality", r"tester\w*", "sdet", "qualidade de software",
                 r"automacao de testes?", "in test"),
    "INFRA": _regex(r"infra\w*", "suporte", "support", r"help ?desk", r"service ?desk", "redes?", r"network\w*", "noc",
                    "sysadmin", "sys admin", "dba", r"administrador\w* de (sistemas|redes|banco\w*|dados)", "n1", "n2",
                    "n3", "datacenter", "arquiteto de integracoes", "integracoes", r"database admin\w*",
                    "banco de dados"),
    "PROGRAMACAO": _regex("devs?", r"desenvolv\w+", r"programa\w+", r"developer\w*", r"engenheir\w* de software",
                          r"software (engineer|developer)\w*", r"back ?end", r"front ?end", r"full ?stack", "mobile",
                          "analista de sistemas?", "analista de desenvolvimento", "arquiteto de (software|solucoes)",
                          "solutions architect", "software architect", "tech lead", "lider tecnico", "java", "python",
                          "react", "angular", "node", "android", "ios", "web", "software"),
}

_DESCRICAO = {
    "DEVOPS": _regex(r"dev ?ops", "sre", r"ci ?cd", "terraform", "observabilidade", "site reliability",
                     "infraestrutura como codigo", "infrastructure as code", "pipelines? de deploy"),
    "DADOS": _regex("engenharia de dados", r"data engineer\w*", r"power ?bi", "etl", "data warehouse", "data lake",
                    "pipelines? de dados", "business intelligence", "machine learning", "cientista de dados",
                    "data science", "analytics", "dataviz"),
    "QA": _regex("testes? automatizados?", "automacao de testes?", "selenium", "cypress", "qa", "plano de testes?",
                 "casos? de teste", "sdet"),
    "INFRA": _regex("infraestrutura", "active directory", "noc", "dba", "redes", "suporte tecnico", r"help ?desk",
                    r"service ?desk", "sysadmin", "servidores", "datacenter"),
    "PROGRAMACAO": _regex("desenvolvimento de (software|sistemas|aplicacoes|apis?)", "programacao", r"back ?end",
                          r"front ?end", r"full ?stack", "developer", r"desenvolvedor\w*", "java", "spring", "react",
                          "angular", "python", "c#", r"\.net", "node", "microsservicos", "apis?"),
}

_CLOUD = _regex(r"cloud( engineer\w*)?", "engenheiro de nuvem", "nuvem")


def _normalizar(s):
    if not s:
        return ""
    s = unicodedata.normalize("NFD", s)
    s = "".join(c for c in s if not unicodedata.combining(c)).lower()
    s = s.replace("data center", "datacenter")
    s = re.sub(r"administrador\w* de (banco\w* de )?dados", "dba", s)
    s = re.sub(r"banco\w* de dados", "dba", s)
    return re.sub(r"[()\[\]/|,.\-—_:;]", " ", s)


def _por_titulo(t):
    for segmento, padrao in _TITULO.items():
        if padrao.search(t):
            return segmento
        # Cloud é infraestrutura (SRE, platform e CI/CD já caíram em DEVOPS), mas "Desenvolvedor Cloud" é dev
        if segmento == "INFRA" and _CLOUD.search(t) and not _TITULO["PROGRAMACAO"].search(t):
            return "INFRA"
    return "OUTRO"


def classificar_segmento(titulo, descricao):
    do_titulo = _por_titulo(_normalizar(titulo))
    if do_titulo != "OUTRO":
        return do_titulo
    desc = _normalizar(descricao)
    melhor, maximo = "OUTRO", 0
    for segmento, padrao in _DESCRICAO.items():
        n = len(padrao.findall(desc))
        if n > maximo:
            melhor, maximo = segmento, n
    return melhor


# --- Geração do SQL ------------------------------------------------------------------------------------------------

_COLUNAS_VAGA = ("id", "fonte", "titulo", "empresa", "cidade", "uf", "modelo", "url", "descricao", "publicada_em",
                 "coletada_em", "obrigatorias", "desejaveis", "segmento", "chave", "tambem_em", "aberta",
                 "encerrada_em", "conferida_em")


def _lit(v):
    """Valor como literal SQL. Texto vai entre aspas simples (aspas dobradas) e sem caractere nulo."""
    if v is None:
        return "NULL"
    if isinstance(v, bool):
        return "TRUE" if v else "FALSE"
    if isinstance(v, int):
        return str(v)
    return "'" + str(v).replace("\x00", "").replace("'", "''") + "'"


def _skills(texto):
    vistas, saida = set(), []
    for s in (texto or "").split("|"):
        s = s.strip()
        if s and s not in vistas:
            vistas.add(s)
            saida.append(s)
    return saida


def _linhas(conn):
    conn.row_factory = sqlite3.Row
    vagas = conn.execute("SELECT * FROM vaga ORDER BY coletada_em, id").fetchall()
    etapas = conn.execute("SELECT vaga_id, status, quando FROM etapa ORDER BY rowid").fetchall()
    lembretes = conn.execute("SELECT vaga_id, tipo, quando FROM lembrete ORDER BY rowid").fetchall()
    return vagas, etapas, lembretes


def _converter(vagas, etapas):
    """Devolve (linhas de coleta.vaga, linhas de coleta.requisito, linhas de app.vaga_situacao)."""
    ultima_etapa = {}
    for e in etapas:
        ultima_etapa[e["vaga_id"]] = max(ultima_etapa.get(e["vaga_id"], 0), e["quando"])
    out_vaga, out_req, out_sit = [], [], []
    for v in vagas:
        segmento = classificar_segmento(v["titulo"], v["descricao"])
        encerrada = v["status"] == "ENCERRADA"
        fim = (v["conferida_em"] if v["conferida_em"] is not None else v["coletada_em"]) if encerrada else None
        out_vaga.append((v["id"], v["fonte"], v["titulo"], v["empresa"], v["cidade"], v["uf"], v["modelo"], v["url"],
                         v["descricao"], v["publicada_em"], v["coletada_em"], v["obrigatorias"], v["desejaveis"],
                         segmento, v["chave"], v["tambem_em"], not encerrada, fim, v["conferida_em"]))
        vistos = set()
        for tipo, texto in (("OBRIGATORIA", v["obrigatorias"]), ("DESEJAVEL", v["desejaveis"])):
            for skill in _skills(texto):
                if (tipo, skill) not in vistos:
                    vistos.add((tipo, skill))
                    out_req.append((v["id"], skill, tipo, segmento, v["coletada_em"], fim))
        if v["status"] != "NOVA":
            quando = ultima_etapa.get(v["id"], v["conferida_em"] if v["conferida_em"] is not None else v["coletada_em"])
            out_sit.append((v["id"], v["status"], quando))
    return out_vaga, out_req, out_sit


def resumir(conn):
    vagas, etapas, lembretes = _linhas(conn)
    v, r, s = _converter(vagas, etapas)
    return {"vaga": len(v), "requisito": len(r), "vaga_situacao": len(s), "etapa": len(etapas),
            "lembrete": len(lembretes)}


def gerar_sql(conn):
    vagas, etapas, lembretes = _linhas(conn)
    out_vaga, out_req, out_sit = _converter(vagas, etapas)
    L = ["-- Dados do radar-vagas (SQLite) para o GapRadar. Gerado por scripts/exportar_para_gapradar.py.",
         "-- Tem dados pessoais: não suba no Git. Pode ser aplicado mais de uma vez (não duplica).",
         "BEGIN;", ""]
    cols = ", ".join(_COLUNAS_VAGA)
    for r in out_vaga:
        L.append(f"INSERT INTO coleta.vaga ({cols}) VALUES ({', '.join(_lit(x) for x in r)}) "
                 "ON CONFLICT (id) DO NOTHING;")
    L.append("")
    for r in out_req:
        L.append("INSERT INTO coleta.requisito (vaga_id, skill, tipo, segmento, visto_em, encerrada_em) VALUES "
                 f"({', '.join(_lit(x) for x in r)}) ON CONFLICT (vaga_id, skill, tipo) DO NOTHING;")
    L.append("")
    for r in out_sit:
        L.append("INSERT INTO app.vaga_situacao (vaga_id, status, atualizado_em) VALUES "
                 f"({', '.join(_lit(x) for x in r)}) ON CONFLICT (vaga_id) DO NOTHING;")
    L.append("")
    for tabela, campo, linhas in (("etapa", "status", etapas), ("lembrete", "tipo", lembretes)):
        for r in linhas:
            a, b, c = r[0], r[1], r[2]
            L.append(f"INSERT INTO app.{tabela} (vaga_id, {campo}, quando) SELECT {_lit(a)}, {_lit(b)}, {_lit(c)} "
                     f"WHERE NOT EXISTS (SELECT 1 FROM app.{tabela} WHERE vaga_id = {_lit(a)} AND {campo} = {_lit(b)} "
                     f"AND quando = {_lit(c)});")
        L.append("")
    L.append("COMMIT;")
    return "\n".join(L) + "\n"


def main(argv=None):
    p = argparse.ArgumentParser(description=__doc__.split("\n")[0])
    p.add_argument("--db", default=str(RAIZ / "dados" / "radar.db"), help="SQLite de origem (aberto só para leitura)")
    p.add_argument("--saida", default=str(RAIZ / "dados" / "exportar-gapradar.sql"), help=".sql de destino")
    args = p.parse_args(argv)
    db = Path(args.db)
    if not db.is_file():
        print(f"Não achei o banco: {db}", file=sys.stderr)
        return 1
    conn = sqlite3.connect(f"file:{db.resolve().as_posix()}?mode=ro", uri=True)
    try:
        sql = gerar_sql(conn)
        conn.row_factory = None
        resumo = resumir(conn)
    finally:
        conn.close()
    saida = Path(args.saida)
    saida.parent.mkdir(parents=True, exist_ok=True)
    saida.write_bytes(sql.encode("utf-8"))  # UTF-8 sem BOM, quebra de linha \n
    print(f"Gerado: {saida}")
    for tabela, n in resumo.items():
        print(f"  {tabela}: {n}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
