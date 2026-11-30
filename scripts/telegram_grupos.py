"""Lê as mensagens novas dos grupos e canais do Telegram listados em grupos-telegram.txt, com a SUA conta.

  python scripts\\telegram_grupos.py login   entra na conta uma vez (pede o telefone e o código que chega no Telegram)
  python scripts\\telegram_grupos.py ler     usado pelo Radar na coleta: imprime as mensagens novas em JSON
  python scripts\\telegram_grupos.py sair    desconecta o Radar da conta e apaga a sessão

Só lê. Não manda mensagem, não entra em grupo e não marca nada como lido.
Precisa de TELEGRAM_API_ID e TELEGRAM_API_HASH no .env (crie em https://my.telegram.org > API development tools).
A sessão fica em dados/telegram.session: ela dá acesso à sua conta, não compartilhe esse arquivo.
"""
import asyncio
import json
import os
import re
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

RAIZ = Path(__file__).resolve().parent.parent
DADOS = RAIZ / "dados"
SESSAO = DADOS / "telegram"  # o Telethon acrescenta .session
ESTADO = DADOS / "telegram-grupos.json"
LISTA = RAIZ / "grupos-telegram.txt"
# Na primeira leitura de um grupo, só as mensagens dos últimos dias.
DIAS_INICIAIS = 7
MAX_POR_GRUPO = 300


def chave(nome):
    if os.environ.get(nome):
        return os.environ[nome].strip()
    env = RAIZ / ".env"
    if env.exists():
        for linha in env.read_text(encoding="utf-8").splitlines():
            if linha.strip().startswith(nome + "="):
                return linha.split("=", 1)[1].strip().strip('"')
    return None


def grupos():
    """Uma por linha: o @nome, o nome ou o link t.me/nome (de qualquer mensagem). # começa comentário."""
    if not LISTA.exists():
        return []
    out = []
    for linha in LISTA.read_text(encoding="utf-8").splitlines():
        l = linha.split("#", 1)[0].strip()
        m = re.match(r"^(?:https?://)?(?:t\.me|telegram\.me)/(?:s/)?([A-Za-z0-9_]{4,})", l) or \
            re.match(r"^@?([A-Za-z0-9_]{4,})$", l)
        if m and m.group(1).lower() not in [g.lower() for g in out]:
            out.append(m.group(1))
    return out


def cliente():
    from telethon import TelegramClient
    api_id, api_hash = chave("TELEGRAM_API_ID"), chave("TELEGRAM_API_HASH")
    if not api_id or not api_hash:
        sys.exit("Falta TELEGRAM_API_ID e TELEGRAM_API_HASH no .env (crie em https://my.telegram.org).")
    DADOS.mkdir(exist_ok=True)
    return TelegramClient(str(SESSAO), int(api_id), api_hash)


def links(msg):
    from telethon.tl.types import MessageEntityTextUrl, MessageEntityUrl
    out = []
    texto = msg.message or ""
    for ent, trecho in (msg.get_entities_text() if msg.entities else []):
        url = ent.url if isinstance(ent, MessageEntityTextUrl) else trecho if isinstance(ent, MessageEntityUrl) else None
        if url:
            url = url if re.match(r"^https?://", url) else "https://" + url
            if url not in out:
                out.append(url)
    for url in re.findall(r"https?://[^\s<>()\"']+", texto):
        if url not in out:
            out.append(url)
    return out


async def ler():
    client = cliente()
    await client.connect()
    try:
        if not await client.is_user_authorized():
            print("O Radar não está conectado ao Telegram: rode  python scripts\\telegram_grupos.py login", file=sys.stderr)
            sys.exit(3)
        estado = json.loads(ESTADO.read_text(encoding="utf-8")) if ESTADO.exists() else {}
        desde = datetime.now(timezone.utc) - timedelta(days=DIAS_INICIAIS)
        saida, erros = [], []
        for nome in grupos():
            try:
                entidade = await client.get_entity(nome)
                ultimo = estado.get(nome.lower(), 0)
                maior = ultimo
                async for msg in client.iter_messages(entidade, limit=MAX_POR_GRUPO, min_id=ultimo):
                    if ultimo == 0 and msg.date < desde:
                        break
                    maior = max(maior, msg.id)
                    if not msg.message:
                        continue
                    saida.append({
                        "grupo": nome, "nomeGrupo": getattr(entidade, "title", nome), "id": msg.id,
                        "data": msg.date.isoformat(), "texto": msg.message, "links": links(msg),
                        "link": f"https://t.me/{nome}/{msg.id}",
                    })
                estado[nome.lower()] = maior
            except Exception as e:  # um grupo com problema não para os outros
                erros.append(f"{nome}: {e}")
        ESTADO.write_text(json.dumps(estado, indent=1), encoding="utf-8")
        for e in erros:
            print(e, file=sys.stderr)
        # ensure_ascii: o console do Windows não estraga os acentos
        print(json.dumps({"mensagens": saida, "erros": erros}, ensure_ascii=True))
    finally:
        await client.disconnect()


async def login():
    client = cliente()
    await client.start()  # pergunta o telefone, o código e, se tiver, a senha de duas etapas
    eu = await client.get_me()
    print(f"Conectado como {eu.first_name}. O Radar vai ler: {', '.join(grupos()) or '(nenhum grupo em grupos-telegram.txt)'}")
    await client.disconnect()


async def sair():
    client = cliente()
    await client.connect()
    if await client.is_user_authorized():
        await client.log_out()  # encerra a sessão também na lista de dispositivos do Telegram
    await client.disconnect()
    for arq in DADOS.glob("telegram.session*"):
        arq.unlink()
    print("Radar desconectado do Telegram.")


if __name__ == "__main__":
    acao = sys.argv[1] if len(sys.argv) > 1 else ""
    if acao not in ("login", "ler", "sair"):
        sys.exit(__doc__)
    asyncio.run({"login": login, "ler": ler, "sair": sair}[acao]())
