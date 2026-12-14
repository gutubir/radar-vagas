# Radar de Vagas

Ferramenta pessoal que procura vagas de **desenvolvedor júnior** (remoto no Brasil ou na Grande Florianópolis),
separa em **Combina / Quase lá / Fora** comparando com o meu perfil real, e prepara cada candidatura:
**currículo adaptado em PDF** e **rascunhos das respostas** que as empresas pedem. Eu reviso e clico em
"candidatar". Ela nunca se candidata sozinha nem faz login em site nenhum.

Toda semana, um relatório mostra as tecnologias que mais apareceram nas vagas e quais eu ainda não tenho,
com ideias de projeto para aprender.

**Stack:** Java 17 + Spring Boot 4 · SQLite · React + TypeScript (Vite) · Jsoup · OpenHTMLtoPDF · API do Claude (Anthropic).

## Como usar

```powershell
powershell -ExecutionPolicy Bypass -File scripts\iniciar.ps1
```

Abre em http://localhost:8080. Na primeira vez gera o `.jar` (precisa do JDK 17+). Ao abrir, se ainda não
buscou vagas hoje, busca sozinho.

- **Gupy**: busca automática (API pública do portal, sem login).
- **Remotar** (remotar.com.br): busca automática de vagas remotas no Brasil (API pública do site).
- **InHire**: não tem portal geral, cada empresa tem a própria página (`empresa.inhire.app/vagas`). O Radar lê as
  empresas listadas em `empresas-inhire.txt` (uma por linha, o nome ou o link da página) pela API pública que a
  página usa. A lista já vem com ~150 empresas de tecnologia, consultorias e empresas da Grande Floripa. Empresa com
  página separada (`cielo.inhire.app/tecnologia/vagas`) entra como `cielo/tecnologia`. Para achar mais empresas,
  pesquise no Google `site:inhire.app desenvolvedor`. Antes de buscar a descrição, o Radar descarta pelo título e
  local o que não serve (sênior, fora da região, atendimento, vendas...) e busca 4 empresas por vez.
- **Greenhouse e Lever**: sistemas de vagas com página por empresa (`job-boards.greenhouse.io/stone`,
  `jobs.lever.co/ciandt`). O Radar lê as empresas de `empresas-greenhouse.txt` e `empresas-lever.txt` (o código ou o
  link da página, uma por linha; no Lever, o nome da empresa pode vir depois de um espaço) pela API pública de vagas.
  Já vêm Stone, C6, BTG, XP, Inter, QuintoAndar, VTEX, CI&T, Neon e outras. Para achar mais, pesquise no Google
  `site:job-boards.greenhouse.io desenvolvedor júnior` ou `site:jobs.lever.co desenvolvedor júnior`.
- **Workable**: sistema de vagas com página por empresa (`apply.workable.com/empresa`). O Radar lê as empresas de
  `empresas-workable.txt` (o código ou o link da página, uma por linha, com o nome depois de um espaço se quiser) pela
  API pública de vagas e só guarda as do Brasil. A lista começa vazia: pesquise no Google
  `site:apply.workable.com desenvolvedor júnior brasil` e acrescente as empresas que achar.
- **Enlizt** (Plooral): sistema de vagas de várias empresas de tecnologia de Florianópolis (ACATE), com uma página por
  empresa (`empresa.enlizt.me/vagas`). O Radar lê as empresas de `empresas-enlizt.txt` (o código ou o link da página, uma
  por linha; o nome da empresa pode vir depois de um espaço). A lista traz título e local, e o Radar só abre a página das
  vagas que passam no filtro e ainda não conhece. Também lê o agregador da ACATE (`enlizt.me/aggregator/acate/positions`),
  que junta as vagas de várias empresas de tecnologia de Florianópolis numa lista só. Para achar mais empresas, pesquise no
  Google `site:enlizt.me desenvolvedor`.
- **Programathor**: site só de vagas de programação. Não tem API: o Radar lê a lista de vagas júnior e a página de
  cada vaga nova, devagar (15 s entre pedidos), porque o site limita os acessos. Se ele pedir para esperar, o Radar
  fica com o que já leu e o resto entra na coleta seguinte.
- **Trampos.co**: API pública do site; só entram as vagas das áreas de TI e dados.
- **GitHub**: issues abertas de backend-br/vagas, frontendbr/vagas, react-brasil/vagas e soujava/vagas-java.
  Sem token o GitHub permite 60 pedidos por hora (a coleta usa 4); com `GITHUB_TOKEN` no ambiente, mais.
- **Google Vagas (LinkedIn, Indeed, Glassdoor...)** via JSearch: precisa de `JSEARCH_API_KEY=` no `.env`.
  Como pegar a chave: crie uma conta grátis em rapidapi.com, abra a API "JSearch" (letscrape), assine o plano
  **Basic** (grátis, 200 buscas/mês, sem cartão) e copie a "X-RapidAPI-Key". O Radar busca no máximo uma vez por dia
  e para em 180 no mês. São de 3 a 8 buscas por dia, conforme a cota que sobrou: duas fixas (júnior remoto e júnior
  em Florianópolis) e as outras num rodízio de termos (Java, back-end, full stack, estágio, QA, suporte...). Dias com o
  PC desligado deixam buscas para os outros. O uso fica em `dados/jsearch-uso.json`.
- Só entram vagas de desenvolvimento (ou QA/dados): o Remotar devolve vagas de RH, marketing etc. e o filtro tira.
- **LinkedIn e Indeed**: bloqueiam leitura automática. A tela tem links de busca já filtrados; achou uma vaga
  boa, use **Colar vaga** (link + texto) e ela entra na lista classificada.

### Trilhas: desenvolvimento e DevOps/Infra

No alto da lista há duas trilhas, que **não se misturam**: *Desenvolvimento, QA e dados* e *DevOps e Infra* (DevOps, SRE,
infraestrutura, cloud, sysadmin e estágio na área). A tela mostra uma trilha por vez, cada uma com as suas faixas, o seu
relatório da semana e os seus links de busca. A trilha vem do título da vaga. Vaga de DevOps/Infra não gera aviso no
celular nem entra na contagem do Windows. Suporte técnico, help desk e atendimento continuam de fora.
Um roteiro para aprender Docker, CI e AWS com o projeto Controle de Estoque está em
[docs/guia-devops-controle-de-estoque.md](docs/guia-devops-controle-de-estoque.md).

### Ligar a IA (opcional)

Sem chave, tudo funciona e o currículo e as respostas saem do texto do perfil, com `[COMPLETAR: ...]` onde falta
informação. Com a chave, o Claude reescreve resumo, experiências, projetos e respostas para cada vaga.

1. Crie uma chave em https://console.anthropic.com (é paga por uso: alguns centavos por candidatura).
2. Crie o arquivo `.env` na raiz do projeto com a linha `ANTHROPIC_API_KEY=sua-chave`. (O `.env` não vai para o git.)

### Coleta diária mesmo com o Radar fechado

```powershell
powershell -ExecutionPolicy Bypass -File scripts\agendar.ps1
```

Cria a tarefa "Radar de Vagas - coleta" no Agendador do Windows (todo dia às 8h, log em `dados\coleta.log`).
Quando a coleta automática acha vaga nova que combina com você, aparece um aviso no canto da tela do Windows.

### Aviso no celular (Telegram ou Discord)

Depois da coleta automática, o Radar manda as vagas novas que **combinam** ou estão **quase lá** (cargo, empresa,
local, salário, o que falta e o link). Coleta sem vaga boa não manda nada. Os dois canais são opcionais e
podem funcionar juntos:

- **Telegram**: no Telegram, abra o @BotFather, mande `/newbot` e escolha um nome. Ele responde com o token:
  coloque no `.env` como `TELEGRAM_BOT_TOKEN=...`. Depois abra o seu bot e mande qualquer mensagem (um "oi"):
  na primeira vez, o Radar descobre o seu chat por essa mensagem e guarda em `dados/telegram-chat.txt`.
- **Discord**: no canal, Editar canal → Integrações → Webhooks → Novo webhook → Copiar URL, e coloque no `.env`
  como `DISCORD_WEBHOOK_URL=...`.

No Telegram, cada vaga vem numa mensagem com botões: **✅ Candidatei**, **🗑 Descartar** e **📄 Currículo** (o bot
manda o PDF feito para a vaga). Depois do clique aparece **↩️ Desfazer**. Outras coisas que o bot faz:

- **Importar vaga**: encaminhe ao bot uma vaga de qualquer grupo, ou mande o link (com o texto copiado, se for do
  LinkedIn ou Indeed). Ela entra no Radar já classificada e volta como cartão com os botões.
- **`/link`**: responde com o endereço do túnel do Cloudflare que leva ao Radar (e liga um, se estiver desligado).
  `/desligar_link` desliga o túnel que o bot ligou.
- **Lembrete de retorno**: candidatura parada na mesma etapa há 7 dias ganha um aviso com botões para marcar Teste
  técnico, Entrevista ou Recusado. Repete a cada semana, no máximo 3 vezes, ou até clicar em "Não lembrar mais".
- **Cola da entrevista**: ao marcar Entrevista (no bot ou na tela), chega uma mensagem com o que a vaga pede e o
  quanto você sabe de cada coisa, o que contar dos seus projetos, o que revisar e perguntas para levar. A mesma cola
  aparece no painel da vaga.

O bot só responde a você: o primeiro chat que falou com ele (ou `TELEGRAM_CHAT_ID` no `.env`).

Para testar sem esperar a coleta (manda as 3 vagas boas mais recentes):

```powershell
Invoke-RestMethod -Method Post http://localhost:8080/api/notificacoes/teste
```

O token e o webhook ficam só no `.env`, que não vai para o Git.

### Grupos do Telegram (opcional)

Grupos como a Comunidade Café Bugado não têm página pública: só dá para ler entrando com uma conta. O Radar lê com a
**sua** conta, pelo script `scripts/telegram_grupos.py` (biblioteca Telethon). Ele só lê: não manda mensagem, não entra
em grupo e não marca nada como lido.

1. `python -m pip install --user telethon`
2. Em https://my.telegram.org entre com seu telefone, abra **API development tools** e crie um app (nome e descrição
   quaisquer). Copie o `api_id` e o `api_hash` para o `.env`: `TELEGRAM_API_ID=...` e `TELEGRAM_API_HASH=...`.
3. Num terminal, na pasta do projeto: `python scripts\telegram_grupos.py login`. Ele pede o telefone e o código que
   chega no Telegram (e a senha de duas etapas, se você usa). Só precisa fazer uma vez.
4. Os grupos e canais ficam em `grupos-telegram.txt` (o @nome ou um link t.me de qualquer mensagem do grupo).

Na coleta, as mensagens novas que parecem vaga viram vagas (uma lista "7 vagas da semana", com um link por vaga, vira
várias). Na primeira vez, lê só os últimos 7 dias.

A sessão fica em `dados/telegram.session` e **dá acesso à sua conta**: não compartilhe. Para desconectar o Radar:
`python scripts\telegram_grupos.py sair` (ou encerre a sessão em Telegram > Configurações > Dispositivos).

### Vagas de outro programa (arquivo JSON)

Qualquer programa que salve vagas em JSON pode mandar vagas para o Radar: ponha o arquivo em `dados/entrada/`. Na
próxima coleta (ou no botão **Coletar agora**) as vagas entram como as outras (filtro, faixa, aviso no celular, sem
repetir) e o arquivo vai para `dados/entrada/lidos/`. Um arquivo que não deu para ler vira `.json.erro` e fica lá.

O arquivo pode ser uma lista de vagas ou um objeto com a lista em `"jobs"` ou `"vagas"`. Campos, em português ou
inglês (só título e link são obrigatórios):

| Campo | Também aceita |
|---|---|
| `titulo` | `title`, `position` |
| `url` | `link`, `jobUrl` |
| `empresa` | `company` |
| `local` | `location` ("Remoto", "Florianópolis, SC (Híbrido)") |
| `descricao` | `description` |
| `data` | `listDate`, `date` ("2026-11-28" ou com hora) |

### Vagas gringas

Vaga remota de outro país que aceita quem mora no Brasil fica no atalho **🌎 Gringas**, fora da lista principal, e
chega no Telegram num bloco à parte. Entra quando o local diz LATAM, Américas, "anywhere" ou "worldwide", ou quando a
vaga remota em inglês fala em Brasil/LATAM na descrição. Fica de fora a que exige autorização para trabalhar nos EUA,
Canadá, Reino Unido ou Europa ("must be authorized to work in the US", "US only"), e a presencial no exterior. Nível em
inglês também conta (junior, intern, early career, new grad, associate; manager e director não).

Vagas do LinkedIn aparecem com a fonte `linkedin` e o link sem os parâmetros de rastreio. Vagas com id começando por
`mock-` ficam de fora: são exemplos inventados que alguns raspadores devolvem quando o site bloqueia. Sem descrição, o
Radar só tem o título para saber as tecnologias, então a faixa fica menos precisa.

### Ver o Radar fora de casa (túnel do Cloudflare)

Com o Radar aberto, `cloudflared tunnel --url http://localhost:8080` cria um link `https://...trycloudflare.com` (muda
a cada vez; o comando `/link` do bot do Telegram mostra o atual ou liga um). Quem chega por esse link precisa da senha `RADAR_SENHA` do `.env` (o usuário pode ser qualquer um); sem
ela configurada, o acesso de fora fica fechado. No próprio computador nada muda. Feche o túnel quando não precisar mais.

### No dia a dia

- **Selo "Nova"**: marca as vagas que chegaram desde a sua última visita. Dá para ver só elas.
- **Filtros rápidos**: só remoto, só Grande Floripa, por site e ordenar por maior salário.
- **Vagas repetidas**: a mesma vaga em sites diferentes (mesma empresa e cargo) aparece uma vez só, com o link
  dos outros sites no painel.
- **Etapas da candidatura**: Candidatei, Teste técnico, Entrevista, Proposta e Recusado, com a data de cada
  mudança no painel da vaga.
- **"Você se candidatou?"**: depois de abrir a vaga no site, ao voltar para o Radar ele pergunta e marca para você.
- **Candidatura por e-mail**: no painel da vaga, "Preparar e-mail" escreve o assunto e um texto curto de
  apresentação (com as tecnologias da vaga que você tem e um projeto seu) e acha o e-mail na descrição da vaga.
  "Abrir no e-mail" abre seu programa de e-mail já preenchido; você anexa o PDF e envia. O Radar não envia nada.
- **Tela atualizada sozinha**: a cada meio minuto o Radar confere se chegou vaga nova e recarrega a lista.
- **Vagas encerradas**: depois de cada coleta, o Radar confere se as vagas em que você ainda não se candidatou
  continuam publicadas (Gupy, InHire, Greenhouse, Lever, Trampos e GitHub dizem isso) e marca as que saíram do ar
  como **Encerrada**. Elas somem da lista; "Mostrar descartadas e encerradas" traz de volta.
- **"Falta (estudando)"**: nas vagas Quase lá por causa de uma linguagem que você está estudando, a linha mostra qual.

## O perfil é a fonte da verdade

`perfil.yaml` guarda contato, formação, experiências, projetos e habilidades **com nível**
(`usa`, `basico`, `estudo`). Nada entra no currículo ou nas respostas que não esteja lá: depois que a IA escreve,
uma checagem procura tecnologias fora do perfil e, no currículo, descarta o trecho (fica o texto original) com um
aviso. Editou o perfil? As faixas são recalculadas (`POST /api/perfil/reclassificar`).

Preencha também `respostas:` (pretensão salarial, disponibilidade, início, motivações): a IA não chuta esses dados.

## Como as faixas funcionam

As tecnologias da vaga são reconhecidas por um dicionário (com apelidos: "SpringBoot", "JS", "Postgres"…) e
separadas em obrigatórias e diferenciais pelos títulos de seção da descrição. Só as obrigatórias decidem:
`usa`/`basico` contam como "tem", `estudo` vale meio ponto.

| Faixa | Regra |
|---|---|
| Combina | não falta nada (ou só uma em estudo) |
| Quase lá | faltam 1 ou 2 |
| Fora | faltam 3+, ou nenhuma obrigatória atendida |

Filtros da coleta: júnior/estágio/trainee no título (ou na descrição, se o título não diz o nível), sem
pleno/sênior; remoto no Brasil, ou presencial/híbrido em Florianópolis, São José, Palhoça, Biguaçu e Santo Amaro
da Imperatriz; em português; publicada nos últimos 60 dias.

## Desenvolvimento

```powershell
cd backend; .\mvnw.cmd test          # testes do backend
cd frontend; npm install; npm run dev  # tela em http://localhost:5173 (usa a API em :8080)
cd frontend; npm run build             # gera a tela dentro do backend (src/main/resources/static)
```

Design e plano: `docs/design.md` e `docs/plano.md`.

## Salário

Cada vaga mostra a faixa salarial: o valor escrito na vaga (quando ela informa) ou a faixa de mercado do nível
(estágio R$ 1.600-2.500, trainee R$ 3.000-7.500, júnior CLT R$ 3.000-5.000; PJ ~40% a mais). A resposta de
pretensão salarial usa essa sugestão enquanto `respostas.pretensaoSalarial` do `perfil.yaml` estiver vazio.
As fontes das faixas estão em `EstimadorSalario.java`.

## Gupy e currículos

- `gupy:` no `perfil.yaml` é a lista de habilidades do seu perfil da Gupy (nome exato de lá, até 30). Na
  personalização da candidatura, o painel da vaga mostra as 3 que mais combinam.
- **Salvar na pasta de currículos** copia o PDF para `curriculos/<Empresa - Cargo>/Curriculo <seu nome>.pdf`.
  O nome do arquivo não tem a empresa (o recrutador vê o nome do anexo). A pasta `curriculos/` não vai para o Git.

## Seu perfil fica fora do Git

`perfil.yaml` tem seus dados pessoais (telefone, e-mail, experiências) e está no `.gitignore`. No repositório vai
só o `perfil.exemplo.yaml`, com dados fictícios: na primeira vez que o Radar abre sem `perfil.yaml`, ele copia o
exemplo para você editar. Faça backup do seu `perfil.yaml` por conta própria.
