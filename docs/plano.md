# Radar de Vagas — Plano de implementação

> Execução: nativa (o Claude implementa nesta sessão; revisão independente no fim).

**Objetivo:** app local que coleta vagas de dev júnior (Gupy automático; LinkedIn/Indeed por link colado),
separa em faixas comparando com `perfil.yaml`, gera currículo adaptado em PDF e rascunhos de respostas,
e faz um relatório semanal de tecnologias.

**Arquitetura:** Spring Boot (Java 17) servindo API REST + o build do React. SQLite via `JdbcClient`.
A extração de tecnologias é por dicionário (sempre funciona); a IA (API da Anthropic via HTTP) melhora
a extração e escreve currículo/respostas quando `ANTHROPIC_API_KEY` existe. Coleta diária por
`@Scheduled` com o app aberto e por modo linha de comando (`--coletar`) para o Agendador do Windows.

**Stack:** Spring Boot 4.2.0, Java 17, Maven wrapper, sqlite-jdbc 3.54.1.0, jsoup 1.24.1,
openhtmltopdf-pdfbox 1.2.0, Jackson YAML, JUnit 5; React + TypeScript + Vite.

**Spec:** `docs/design.md`

## Restrições globais

- Nada no currículo/respostas que não esteja no `perfil.yaml`; checagem de verdade depois de gerar.
- Sem login, cookies ou burla de anti-bot em nenhum site. Fonte bloqueada → aviso na tela.
- Filtro: júnior/estágio/trainee; remoto no Brasil OU presencial/híbrido em Florianópolis, São José,
  Palhoça, Biguaçu, Santo Amaro da Imperatriz. Sem vagas internacionais/em inglês.
- Faixas: só obrigatórias decidem; `usa`/`basico` = tem; `estudo` = meio ponto. Combina = falta 0 (ou só
  1 em estudo); Parcial = faltam 1–2; Fora = faltam 3+ ou nenhuma obrigatória atendida.
- Sem chave de IA tudo funciona, menos a escrita por IA (respostas viram modelos com `[COMPLETAR: …]`).
- Chave só em variável de ambiente/`.env`, nunca no git.

## Review Focus

1. Vaga cuja descrição não tem seção "requisitos" separada → tudo vira obrigatória; não pode cair em Fora
   só por citar muitas tecnologias de passagem. (Teste em Task 4: vaga com 6 techs sem seções.)
2. Vaga "remota" que exige morar em SP, ou título "Pleno/Sênior" com "júnior" na descrição → descartar.
   (Testes em Task 3.)
3. A mesma vaga coletada duas vezes (outra execução, ou parâmetros de URL diferentes) → uma linha só.
   (Teste em Task 2.)
4. Tecnologia citada como alias ("Spring", "SpringBoot", "JS", "Node", "Postgres") → reconhecida pelo nome
   canônico. (Teste em Task 4.)
5. IA devolve currículo citando tecnologia fora do perfil → checagem marca em vermelho e a parte
   inventada é removida. (Teste em Task 5.)

---

### Task 1: Projeto, perfil e carregamento

**Files:** `backend/` (Spring Initializr: web, jdbc), `perfil.yaml`, `backend/src/main/java/dev/gutubir/radar/perfil/{Perfil.java,PerfilLoader.java,Nivel.java}`, teste `PerfilLoaderTest`.

**Interfaces — Produces:**
- `enum Nivel { USA, BASICO, ESTUDO }`
- `record Perfil(Contato contato, List<Formacao> formacao, List<Experiencia> experiencias, List<Projeto> projetos, Map<String, Nivel> habilidades, List<String> idiomas, Respostas respostas)` com `Contato(nome, cidade, telefone, email, github, linkedin)`, `Experiencia(empresa, cargo, inicio, fim, List<String> bullets, List<String> tecnologias)`, `Projeto(nome, contexto, descricao, List<String> tecnologias, List<String> links)`, `Respostas(pretensaoSalarial, disponibilidade, inicio, modelos, List<String> motivacoes)`.
- `PerfilLoader.carregar(Path) -> Perfil`; `Perfil.nivelDe(String techCanonica) -> Optional<Nivel>`.

- [ ] Teste: carrega `perfil.yaml` de exemplo; `nivelDe("Java") == USA`; campo ausente em `respostas` vira null sem erro.
- [ ] `perfil.yaml` real montado do currículo + GitHub (Deltacom set/2026–atual; HikVision set/2025–ago/2026; Python/FastAPI/helpdesk-recorder; RGC; JG; contribuições). Respostas vazias.
- [ ] `./mvnw test` passa. Commit.

### Task 2: Vaga e banco

**Files:** `vaga/{Vaga.java,Faixa.java,Status.java,VagaRepository.java}`, `schema.sql`, teste `VagaRepositoryTest`.

**Produces:** `record Vaga(String id, String fonte, String titulo, String empresa, String cidade, String uf, String modelo /*remoto|hibrido|presencial*/, String url, String descricao, Instant publicadaEm, Instant coletadaEm, List<String> obrigatorias, List<String> desejaveis, Faixa faixa, List<String> faltando, Status status)`; `enum Faixa {COMBINA, PARCIAL, FORA}`; `enum Status {NOVA, PREPARADA, CANDIDATADO, DESCARTADA}`.
`VagaRepository.salvarSeNova(Vaga) -> boolean`, `atualizar(Vaga)`, `buscar(String id)`, `listar() -> List<Vaga>`, `coletadasEntre(Instant, Instant)`.
`Vaga.idPara(fonte, url)`: hash do URL sem query string.

- [ ] Testes: salvar duas vezes o mesmo URL com query diferente → `false` na segunda e 1 linha; status atualizado persiste.
- [ ] SQLite em `dados/radar.db` (pasta criada no start). Commit.

### Task 3: Coleta Gupy, importação manual e filtro

**Files:** `coleta/{FonteVagas.java,GupyFonte.java,ImportadorManual.java,FiltroVagas.java,ColetaService.java}`, testes `FiltroVagasTest`, `GupyFonteTest` (JSON gravado em `src/test/resources/gupy.json`).

**Produces:** `interface FonteVagas { String nome(); List<Vaga> buscar() throws IOException; }`;
`GupyFonte`: GET `https://portal.gupy.io/api/job-search/jobs?jobName=<termo>&limit=100&offset=<n>` para termos `desenvolvedor junior`, `desenvolvedor júnior`, `programador junior`, `estágio desenvolvimento`, `estagio programação`, `trainee desenvolvimento`; pagina até página curta (máx 3); 300 ms entre pedidos; descarta vaga confidencial; descrição HTML → texto (jsoup).
`FiltroVagas.aceita(Vaga) -> boolean` (regras da Restrição global; título com pleno/sênior/sr/senior/lead/especialista/coordenador → fora; remoto com "residir em"/"morar em" outro estado → fora).
`ImportadorManual.importar(String urlOuTexto) -> Vaga` (URL: tenta jsoup sem login; se vier página de bloqueio/login, lança `BloqueadoException` pedindo para colar o texto).
`ColetaService.coletar() -> ResultadoColeta(int novas, Map<String,String> erros)`.

- [ ] Testes do filtro: júnior remoto ok; Palhoça híbrido ok; São Paulo presencial fora; "Desenvolvedor Pleno" fora; remoto "necessário residir em SP" fora.
- [ ] Teste Gupy com JSON gravado (sem rede). Commit.

### Task 4: Tecnologias e faixas

**Files:** `tech/{DicionarioTech.java,ExtratorTech.java}`, `match/Classificador.java`, testes.

**Produces:** `DicionarioTech.canonicas(String texto) -> Set<String>` (aliases: Spring/SpringBoot→Spring Boot, JS→JavaScript, TS→TypeScript, Node/NodeJS→Node.js, Postgres→PostgreSQL, C#/CSharp→C#, .NET/dotnet, Golang→Go, etc.);
`ExtratorTech.extrair(String descricao) -> Requisitos(List<String> obrigatorias, List<String> desejaveis)`: seções cujo título contém diferencial/desejável/plus/"será um" → desejáveis, resto → obrigatórias; com IA disponível, usa a IA e cai para o dicionário em erro.
`Classificador.classificar(Requisitos, Perfil) -> Classificacao(Faixa faixa, List<String> faltando, List<String> emEstudo)`.

- [ ] Testes: aliases; seção "Diferenciais" separa; regra das faixas (0 faltando→COMBINA; 1 em estudo→COMBINA; 2→PARCIAL; 3→FORA); vaga sem seções com 6 techs das quais 5 ele tem → COMBINA/PARCIAL, nunca FORA. Commit.

### Task 5: Preparar candidatura (IA, currículo, respostas, checagem)

**Files:** `ia/ClienteClaude.java`, `preparar/{CurriculoAdaptado.java,MontadorCurriculo.java,RenderizadorPdf.java,EscritorRespostas.java,ChecagemVerdade.java,PreparoService.java}`, template `templates/curriculo.html`, testes.

**Produces:** `ClienteClaude.disponivel()`, `ClienteClaude.texto(String modelo, String sistema, String usuario, int maxTokens) -> String` (POST `/v1/messages`, modelos `claude-haiku-5-5` e `claude-sonnet-5-5`).
`MontadorCurriculo.montar(Perfil, Vaga) -> CurriculoAdaptado(resumo, List<String> habilidadesOrdenadas, List<Experiencia>, List<Projeto>)`: determinístico (ordena por sobreposição com a vaga); com IA, reescreve só o resumo e os bullets a partir do perfil.
`RenderizadorPdf.gerar(CurriculoAdaptado, Contato) -> byte[]` com o visual do currículo atual.
`EscritorRespostas.responder(Perfil, Vaga, String pergunta) -> Resposta(texto, List<String> avisos)`; perguntas padrão: apresentação, por que esta empresa, projeto de que se orgulha, pretensão salarial, disponibilidade.
`ChecagemVerdade.verificar(String texto, Perfil) -> List<String> techsNaoNoPerfil`.
`PreparoService.preparar(String vagaId) -> Preparo(pdfPath, List<Resposta>)`; salva em `dados/candidaturas/<empresa>-<id>/`.

- [ ] Testes: checagem acha "Kubernetes" num texto quando o perfil não tem; currículo determinístico coloca Java/Spring antes de Python numa vaga Java; PDF gerado começa com `%PDF`; sem chave as respostas têm `[COMPLETAR` para salário vazio. Commit.

### Task 6: API, relatório semanal e agendamento

**Files:** `web/{VagaController.java,PerfilController.java,RelatorioController.java}`, `relatorio/RelatorioSemanal.java`, `RadarApplication` (modo `--coletar`), `scripts/agendar.ps1`, testes.

**Produces:** `GET /api/vagas`, `POST /api/coletar`, `POST /api/vagas/importar {texto}`, `POST /api/vagas/{id}/preparar`, `GET /api/vagas/{id}/curriculo.pdf`, `POST /api/vagas/{id}/perguntar {pergunta}`, `PATCH /api/vagas/{id} {status}`, `GET /api/relatorio?semana=YYYY-Www`, `GET /api/perfil`, `GET /api/links-busca` (LinkedIn/Indeed já filtrados).
`RelatorioSemanal.gerar(LocalDate segunda) -> Relatorio(totalVagas, List<ContagemTech> ranking, List<ContagemTech> topFaltando /*3*/, Map<String,String> sugestoesProjeto, List<SemanaResumo> evolucao)`.
`@Scheduled` 8h; `agendar.ps1` cria tarefa diária 8h rodando `java -jar ... --coletar`.

- [ ] Teste do relatório com vagas fixas: ranking e top 3 que faltam corretos. Commit.

### Task 7: Tela React

**Files:** `frontend/` (Vite React TS), build copiado para `backend/src/main/resources/static`.

Uma página: cabeçalho com total do dia e status das fontes; três blocos (Combina, Parciais, Fora recolhido); filtros (fonte, status, texto); botões "Buscar no LinkedIn/Indeed" e "Colar vaga"; painel da vaga com PDF, respostas editáveis + copiar, campo "colar pergunta", status. Aba Relatório com ranking e gráfico simples da evolução.

- [ ] `npm run build` sem erros; app abre em `http://localhost:8080` e lista as vagas reais. Commit.

### Task 8: Verificação final

- [ ] Coleta real da Gupy, preparo de uma vaga real, PDF aberto e conferido; `./mvnw test` verde; README com como rodar, como pôr a chave e como agendar.
