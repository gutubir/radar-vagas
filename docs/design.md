# Radar de Vagas — Design

Data: 2026-11-28 · Status: rascunho para aprovação

## 1. Por quê

O Rafael (estudante de Ciência da Computação na Unisul, hoje no suporte técnico N1) procura a primeira vaga
de **desenvolvedor júnior, remota ou na Grande Florianópolis**. O gargalo não é falta de vagas: é o **tempo
gasto em cada candidatura**. Ele adapta o currículo na mão para cada vaga e responde as perguntas
extras ("por que esta empresa?", "fale de um projeto"…), uma por uma.

Automatizar a candidatura inteira foi descartado: LinkedIn e Indeed proíbem bots, detectam e punem a
conta, aparecem CAPTCHAs, e respostas genéricas queimam a candidatura. A ferramenta faz o trabalho
chato e **o Rafael revisa e clica em "candidatar"**.

Bônus: a ferramenta vira projeto de portfólio (Python, IA, scraping, frontend).

## 2. Objetivos

1. **Buscar vagas todo dia** (LinkedIn e Gupy no início; Indeed depois, se der) com os filtros:
   júnior/estágio/trainee e (**remoto no Brasil** **ou** presencial/híbrido na Grande Florianópolis:
   Florianópolis, São José, Palhoça, Biguaçu, Santo Amaro da Imperatriz). Fora: vagas internacionais,
   vagas em inglês e "remoto" que exige morar em outro estado. Tudo em português. Tirar duplicadas
   (mesma vaga em mais de um site).
2. **Separar em faixas**, comparando o que a vaga pede com o perfil real do Rafael:
   - ✅ **Combina**: as tecnologias principais estão no perfil
   - 🟡 **Parcial**: falta 1–2 coisas (mostrar quais)
   - ⛔ **Fora**: quase nada em comum (recolhido por padrão)
3. **Preparar a candidatura** de uma vaga com um clique:
   - currículo adaptado em PDF (mesma base, reordenando e destacando o que a vaga pede)
   - rascunho das respostas, usando informação real da vaga e da empresa
   - campo "colar pergunta" para gerar a resposta de qualquer pergunta extra que apareça na hora
4. **Relatório semanal de mercado**: tecnologias que mais aparecem nas vagas da semana (inclusive as
   "fora"), top 3 que o Rafael **não tem**, quantas vagas cada uma liberaria e uma ideia de projeto
   pequeno para aprender cada uma. Mostrar a evolução semana a semana.
5. Marcar o andamento de cada vaga: nova → preparada → candidatado → descartada.

## 3. Fora do escopo (por enquanto)

- Enviar a candidatura sozinho, preencher formulários nos sites ou fazer login nas contas do Rafael.
- Vagas pleno/sênior.
- Acompanhar o processo depois da candidatura (entrevistas, respostas de RH).
- Rodar na nuvem ou no celular: roda no PC dele.

## 4. Anti-objetivos (se acontecer, falhou mesmo "funcionando")

- **Inventar experiência.** Nada entra no currículo que não esteja no perfil. Pode reordenar, reescrever,
  mostrar habilidades transferíveis ("Java/Spring: POO e APIs REST") e marcar "em estudo" o que estiver
  em estudo de verdade. Nunca afirmar uma tecnologia que ele não usou.
- **Arriscar a conta do LinkedIn.** A busca não usa login nem cookies dele.
- **Respostas com cara de robô.** Texto genérico que serviria para qualquer empresa é falha.
- **Burlar CAPTCHA** ou bloqueio anti-bot. Se um site bloquear, a fonte fica de fora e a tela avisa.
- Encher a tela de vaga irrelevante (pleno/sênior, outra cidade, presencial em SP).

## 5. Restrições e fatos importantes

- **As perguntas extras só aparecem na hora de se candidatar** (Easy Apply do LinkedIn, formulário da
  Gupy) e não dá para lê-las sem login. Por isso a ferramenta (a) gera de antemão as respostas que quase
  sempre caem (por que a empresa, apresentação, um projeto, pretensão salarial, disponibilidade) e
  (b) tem o campo "colar pergunta" para o resto.
- **Fontes:**
  - Gupy: API pública de busca de vagas do portal (sem login). Verificar o endpoint e os campos atuais na
    implementação.
  - LinkedIn: listagem pública de vagas (a mesma que aparece sem login). Volume baixo (1 busca por dia,
    poucas páginas, com pausa entre os pedidos). Isso também contraria os termos do LinkedIn, mas não
    envolve a conta do Rafael; se ficar instável, vira "abrir a busca já filtrada no navegador".
  - Indeed: tentar por último; se aparecer bloqueio, fica de fora.
- **Custo de IA**: API da Anthropic, paga por uso. A meta é ficar em poucos reais por mês. O Rafael
  precisa criar a conta e a chave da API ele mesmo; a chave fica num arquivo `.env` que nunca vai para o git.
- Roda no Windows 11 do Rafael. Agendamento pelo Agendador de Tarefas do Windows.

## 6. O perfil (fonte da verdade)

Um arquivo `perfil.yaml`, editado pelo Rafael, é a **única** fonte do que pode entrar no currículo:
dados de contato, formação, experiências (com bullets), projetos (com tecnologias e links) e habilidades
**com nível** (`usa`, `básico`, `em estudo`).

O perfil também guarda os dados das respostas comuns, preenchidos pelo Rafael (se estiverem vazios,
a resposta fica com um espaço marcado para ele completar; a IA não chuta): pretensão salarial (faixa),
disponibilidade de horário (levando em conta a faculdade), quando pode começar, modelo de trabalho
aceito, e uma lista curta de motivações e interesses reais (para o "por que esta empresa?").

Montagem inicial (feita uma vez, revisada pelo Rafael antes de valer):
- currículo atual: `C:\Users\Rafael Gutubir\Downloads\Curriculo Rafael Gutubir Atualizado.pdf`
  (também é o modelo visual do currículo gerado)
- repositórios do GitHub `gutubir`, inclusive os privados, e as contribuições em
  `fabrodiego/api_academia_rgc_chatbot` e `LucasRobertodaRosa/A3-GESTAO-DE-ESTOQUE`

Já se sabe que estão faltando no currículo: Python + FastAPI + IA (`helpdesk-recorder`),
`ExpeditionSystem` (Python), o frontend da Academia RGC com chatbot, o site da JG Empreiteira e as
contribuições acima. Experiência atualizada: **HikVision – Suporte Técnico N1, set/2025 a ago/2026**
(saiu em 31/08/2026) e **Deltacom – Suporte Helpdesk, set/2026 até hoje** (atende usuários, identifica
erros no sistema e repassa com diagnóstico para desenvolvimento e QA, faz atualizações). Na Deltacom,
destacar o lado próximo de desenvolvimento (análise de bugs, reprodução, ponte com dev/QA), sem
exagerar o que ele faz.

Acesso ao GitHub (escolha do Claude): pelo login do `gh` que já existe no PC, sem token novo no `.env`.

Um botão "atualizar do GitHub" sugere novidades (repositório novo, linguagem nova), mas **nunca grava no
perfil sozinho**. O Rafael aprova.

## 7. Abordagens consideradas

| | Abordagem | Prós | Contras |
|---|---|---|---|
| **A** ✔ | **App próprio em Python no PC**, agendado, com página local | Controle total, custo baixo, vira portfólio | Mais código pra construir e manter |
| B | Rotina agendada do Claude Code fazendo tudo | Quase nenhum código | Pouco controle, gasta o uso do Claude, não vira projeto dele |
| C | Ferramentas prontas (alertas + comparadores de currículo) | Zero construção | Não cobrem a Gupy direito nem fazem o relatório semanal |

**Escolhida: A** (escolha do Rafael), principalmente pelo valor de portfólio.

## 8. Como funciona

```
[Agendador do Windows, 8h]
      │
      ▼
 coletores (gupy, linkedin, indeed*) ──► normaliza + remove duplicadas ──► SQLite
      │
      ▼
 extração de tecnologias da vaga (IA barata) ──► comparação com perfil.yaml ──► faixa
      │
      ▼
 página local (http://localhost) ── [Preparar] ──► currículo PDF + respostas (IA melhor)
      │
 [segunda-feira] relatório semanal de mercado
```

- **Coleta:** um coletor por site, todos devolvendo o mesmo formato de vaga (título, empresa, local,
  remoto?, nível, descrição, link, data, fonte). Um site que falhar não derruba os outros; a falha
  aparece na tela.
- **Filtro de nível e local:** primeiro por regra (palavras como júnior/jr/estágio/trainee; descartar
  pleno/sênior/sr/lead), depois a IA confirma os casos ambíguos.
- **Faixas:** a IA lê a descrição e devolve as tecnologias **obrigatórias** e as **desejáveis**; a
  comparação com o perfil é feita por código (não pela IA), para ser previsível e explicável
  ("falta: C#, Azure"). Regra (escolha do Claude, ajustável): só as **obrigatórias** decidem a faixa.
  Nível `usa` ou `básico` conta como tem; `em estudo` conta como meio ponto e aparece como "em estudo: X".
  Combina = todas as obrigatórias atendidas (ou falta no máximo uma em estudo); Parcial = faltam 1–2;
  Fora = faltam 3 ou mais, ou a stack principal da vaga é outra. As desejáveis não mudam a faixa, mas
  aparecem na vaga e entram na contagem do relatório semanal.
- **Preparar:** só quando o Rafael clica (não gasta IA com vaga que ele não quer). Gera:
  - currículo: modelo HTML com o visual do currículo atual, preenchido com o perfil reordenado para a
    vaga, exportado em PDF
  - respostas: as perguntas comuns já respondidas e o campo "colar pergunta"
  - "informação real da empresa" (escolha do Claude): o texto da vaga + a página de carreira da empresa na
    Gupy ou o site da empresa, quando der pra ler sem login e sem bloqueio. Sem Glassdoor nem LinkedIn
    "Sobre". Se não conseguir ler, usa só a vaga e avisa.
  - checagem automática depois de gerar: toda tecnologia citada no currículo e nas respostas tem que
    existir no perfil; se não existir, a tela avisa em vermelho
- **Relatório semanal:** contagem de tecnologias nas vagas da semana × perfil, top 3 que faltam,
  sugestão de projeto para cada uma e um gráfico simples da evolução.

## 9. A tela

Uma página só:

```
┌ Hoje — 27 vagas novas ·  LinkedIn ✓  Gupy ✓  Indeed ✗ (bloqueado) ┐
│ ✅ COMBINAM (8)                                                    │
│  Dev Jr Java · Empresa X · Remoto · Gupy        [Preparar] [Abrir] │
├────────────────────────────────────────────────────────────────────┤
│ 🟡 PARCIAIS (5)   cada vaga mostra "falta: Docker avançado, Go"    │
├────────────────────────────────────────────────────────────────────┤
│ ⛔ FORA (14)       recolhido                                        │
└────────────────────────────────────────────────────────────────────┘
  [📊 Relatório da semana]  [👤 Perfil]  [Filtro: fonte · status · busca]
```

"Preparar" abre a vaga com o currículo gerado (ver/baixar PDF), as respostas (editáveis, com botão de
copiar) e o campo "colar pergunta".

## 10. Decisões técnicas (escolhas do Claude, o Rafael pode mudar)

- **Linguagem e backend:** Java 17 (o JDK já instalado no PC) + Spring Boot, build com Maven wrapper (decisão do Rafael em 2026-11-28: é a stack do
  currículo dele e a mais pedida nas vagas júnior da região).
- **Banco:** SQLite, um arquivo local (sem precisar subir Docker todo dia; dá pra trocar por PostgreSQL).
- **Frontend:** React + TypeScript + Vite.
- **Leitura de páginas:** cliente HTTP do Java + Jsoup.
- **PDF:** modelo HTML renderizado para PDF (OpenHTMLtoPDF, ou Playwright para Java se o visual exigir).
- **IA:** SDK oficial da Anthropic para Java. Modelo barato (Haiku) para extrair tecnologias e classificar;
  modelo melhor (Sonnet) para o currículo e as respostas. Sem chave, tudo funciona menos a IA: a extração
  de tecnologias cai para um dicionário de palavras-chave.
- **LinkedIn:** a listagem pública passou a responder com checagem anti-bot (verificado em 2026-11-28).
  Como não burlamos bloqueio, o LinkedIn vira: botão que abre a busca já filtrada no navegador + campo
  "colar link/texto da vaga" que importa a vaga para a ferramenta. A preparação continua automática.
- **Pasta:** `C:\Users\Rafael Gutubir\projetos\radar-vagas` (fora do OneDrive, para a sincronização
  não brigar com `node_modules` e o ambiente virtual do Python). Repositório git próprio, pode ir pro
  GitHub como projeto de portfólio.
- **Agendamento:** Agendador de Tarefas do Windows. Coleta diária às 8h; relatório na segunda.

## 11. Fica para quem construir

Estrutura de pastas, esquema do banco, prompts, forma exata de identificar duplicadas, tratamento de
limite de requisições, testes, e o melhor jeito de ler as fontes no momento da implementação.

## 12. Em aberto

1. O Rafael precisa criar a chave da API da Anthropic (sem ela, tudo funciona menos a parte de IA).
2. Pretensão salarial, horário e motivações no perfil: o Rafael preenche.

Status: aprovado pelo Rafael em 2026-11-28 ("já pode começar").
