# Radar de Vagas: guia para o Claude

App local que coleta vagas de dev júnior/estágio (remoto no Brasil ou Grande Florianópolis), filtra, classifica
pelo `perfil.yaml`, estima salário e monta currículo PDF e respostas. Uso pessoal, no Windows. O README explica o
uso; `docs/design.md` e `docs/plano.md` contam como o projeto foi planejado.

## Stack
- Backend: Java 17 + Spring Boot 4 (Jackson 3, pacote `tools.jackson`), SQLite em `dados/radar.db`, Maven (`mvnw.cmd`).
- Frontend: React + TypeScript + Vite em `frontend/`. O build vai para `backend/src/main/resources/static`, então
  os arquivos gerados entram no commit junto com a mudança da tela.
- Script Python `scripts/telegram_grupos.py` (Telethon) lê os grupos do Telegram com a conta do usuário.

## Comandos (PowerShell)
- Testes: em `backend`, `.\mvnw.cmd -q test "-DargLine=-Djdk.net.unixdomain.tmpdir=C:\\Users\\RAFAEL~1\\projetos\\radar-vagas\\dados" > ..\dados\test.log`
  (sem o argLine o Java 17 falha com a pasta TEMP longa). Conte o resultado em `target/surefire-reports/TEST-*.xml`.
- Build do jar: em `backend`, `.\mvnw.cmd -q -DskipTests package`.
- Build da tela: em `frontend`, `npm run build`.
- Reiniciar o servidor (porta 8080): pare o processo que escuta na 8080, gere o jar e abra com
  `Start-Process cmd.exe '/c','title Radar de Vagas && "<raiz>\scripts\rodar.cmd"' -WindowStyle Minimized`.
  Use `/c`, nunca `/k`: com `/k` cada reinício deixa uma janela vazia aberta. Feche janelas "Radar de Vagas" antigas.
- Para esperar o servidor subir, cheque `Get-NetTCPConnection -LocalPort 8080 -State Listen` num laço curto;
  laços com `Invoke-WebRequest` travam.
- Coleta manual: `POST http://localhost:8080/api/coletar` (sem senha no localhost). Essa coleta não manda aviso no
  Telegram; só a automática avisa.

## Onde fica cada coisa
- `backend/.../coleta/`: as fontes (`FonteVagas`: `nome()`, `ativa()`, `buscar()`), uma por site (Gupy, Remotar,
  Greenhouse, Lever, InHire, Enlizt, Programathor, Trampos, GitHub, JSearch/Google Vagas, Telegram, arquivos JSON).
  `ColetaService` roda filtro → classificação → `salvarSeNova` → aviso. `FiltroVagas` decide nível, área, local e
  "vaga gringa" (modelo `exterior`). `LocalEscrito` interpreta locais escritos à mão.
- `backend/.../vaga/`: `Vaga` (o id sai do link: mesmo anúncio, mesmo id) e `VagaRepository` (também junta a mesma
  vaga vinda de sites diferentes por empresa + título).
- `match/`, `salario/`, `preparar/` (currículo e respostas), `telegram/` (bot com botões), `web/` (API REST).
- Empresas acompanhadas: `empresas-greenhouse.txt`, `empresas-lever.txt`, `empresas-inhire.txt`, `empresas-enlizt.txt` (uma por linha,
  `slug Nome`). Grupos do Telegram: `grupos-telegram.txt`.
- `dados/entrada/`: arquivos JSON de vagas de outro programa; depois de lidos vão para `dados/entrada/lidos/`.

## Regras
- Commits só com o usuário gutubir, sem linha `Co-Authored-By`. Push só quando o Rafael pedir ou já tiver combinado.
- Nunca versionar nem mostrar: `perfil.yaml`, `.env`, `curriculos/`, `dados/` (inclui `telegram.session` e os `.db`).
  Chaves ficam só no `.env` e nunca aparecem no chat. O repositório é público.
- Não fingir navegador nem burlar proteção contra robôs (LinkedIn, Indeed e afins). Fonte nova só por API ou página
  pública que o `robots.txt` permite. O raspador de LinkedIn que o Rafael roda por conta própria não é integrado nem
  configurado pelo Claude: o Radar só lê o JSON que ele deixa em `dados/entrada/`. As anotações dele de como gera
  esse arquivo ficam em `dados/entrada/COMO-USAR.txt` (fora do Git; o Radar só lê `.json`). Se ele perguntar o
  comando, aponte esse arquivo.
- Nunca digitar código ou senha do Telegram do Rafael; o login é ele que faz.
- Não ligar a IA paga para currículos sem o Rafael decidir.
- Teste primeiro (TDD): escreva o teste, veja falhar, implemente, rode a suíte inteira.
- Edite código com a ferramenta Edit/Write. Scripts em Python ou sed já quebraram os `\\b` e `\n` das strings Java.
- PowerShell 5: `Out-File`/`Set-Content -Encoding utf8` gravam BOM. Para arquivos que o Radar lê, grave sem BOM
  (`[IO.File]::WriteAllText(caminho, texto, (New-Object Text.UTF8Encoding $false))`).
- Textos da tela, avisos e mensagens em português simples.

## Ideias combinadas e ainda não feitas
- Ler os e-mails de alerta de vagas do LinkedIn e do Indeed (falta saber qual e-mail recebe).
- Lista de empresas favoritas: destaque na tela e aviso no Telegram mesmo na faixa "Quase lá".
- Agibank no Greenhouse (`agibank`); fonte para a página de vagas da Dígitro (digitro.com/trabalhe-conosco).
- Fonte genérica para sites SuccessFactors (ex.: careers.ey.com), se valer a pena.
