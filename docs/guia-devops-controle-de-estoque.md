# Guia: Controle de Estoque com Docker, CI e AWS

Um roteiro para **aprender** DevOps usando um projeto que você já tem. A ideia não é eu fazer e você ter no
currículo: é você fazer, entender cada passo e conseguir explicar numa entrevista. Por isso cada fase tem o que
conferir e perguntas que você deve saber responder **sem olhar**.

Os repositórios são o `gutubir/Estoque-BackEnd` (Java 21, servidor HTTP do JDK na porta 5000, PostgreSQL 15 por JDBC,
Maven com Shade) e o `gutubir/Estoque-FrontEnd` (React com Vite, na pasta `estoque-frontend`).

## Como usar este guia

1. Trabalhe em **uma branch por fase** (`docker`, `ci`, `aws`) e faça commits pequenos, com mensagem que diga o que
   mudou e por quê. O histórico do GitHub vira a prova do que você fez.
2. Em cada fase: leia **Por que**, faça **Faça**, confira **Confira** e responda **Explique**. Se não souber
   responder, volte e pesquise antes de seguir. Perguntar para mim "o que esse comando faz?" também vale.
3. Só marque uma tecnologia no seu `perfil.yaml` (Radar) **depois** de ter feito. O Radar usa esse arquivo para
   montar currículo e respostas, então ele deve dizer só a verdade: `Docker` e `GitHub Actions` como `basico`,
   por exemplo, e `AWS` como `estudo` até você ter subido algo de verdade.
4. Anote os erros que apareceram e como resolveu. É a melhor história de entrevista.

---

## Fase 0: o ponto de partida

Leia o `Dockerfile` e o `docker-compose.yml` que já estão no BackEnd e rode `docker compose up --build`. Antes de
mexer, tente achar estes pontos (são pistas, a resposta é sua):

| # | O que observar | Pista para pesquisar |
|---|---|---|
| 1 | O `Dockerfile` tem `CMD` e `ENTRYPOINT`. Qual dos dois vale quando o container sobe? | "Docker CMD vs ENTRYPOINT" |
| 2 | O `ENTRYPOINT` usa `-cp` junto com `-jar`. O `-cp` tem efeito? E o jar já é "fat" (Shade)? Então o download do driver é necessário? | "java -jar ignores -cp", "maven shade plugin" |
| 3 | O jar é copiado de `target/`, então precisa compilar **antes** do `docker build`. Como o build ficaria independente da sua máquina? | "multi-stage build Maven" |
| 4 | Não existe `.dockerignore`. O que entra na imagem sem ele? | "dockerignore" |
| 5 | O container roda como `root`. Por que isso é um risco? | "Dockerfile USER non-root" |
| 6 | A senha `admin123` está escrita no compose e o banco publica a porta 5432. Tudo bem na sua máquina? E na internet? | "docker compose env file" |
| 7 | `depends_on` garante que o banco **terminou de subir** ou só que foi **iniciado**? | "compose healthcheck service_healthy" |

**Explique:** qual a diferença entre imagem e container? O que são camadas e por que a ordem das linhas do
`Dockerfile` muda a velocidade do build?

---

## Fase 1: Docker bem feito

**Por que:** hoje o projeto "roda na sua máquina". Com Docker bem feito ele roda igual em qualquer lugar, inclusive
num servidor da AWS, e quem clona o repositório sobe tudo com um comando.

**Faça:**

- [ ] Reescreva o `Dockerfile` em **duas etapas**: uma com Maven e JDK que gera o jar, e uma final só com o JRE 21
  que copia o jar. Compare o tamanho das imagens (`docker images`).
- [ ] Crie o `.dockerignore` (ao menos `target/`, `.git/`, arquivos de IDE).
- [ ] Rode o container com um usuário comum (`USER`), não `root`.
- [ ] Tire as senhas do compose: use um arquivo `.env` (no `.gitignore`) e um `.env.example` commitado, só com os
  nomes das variáveis.
- [ ] Coloque um `healthcheck` no Postgres e faça o app esperar com `depends_on: condition: service_healthy`.
- [ ] Atualize o README com o passo a passo: clonar, copiar `.env.example` para `.env`, `docker compose up --build`.

**Comandos para praticar:** `docker build`, `docker run`, `docker compose up -d`, `docker compose logs -f app`,
`docker exec -it <container> sh`, `docker ps`, `docker images`, `docker compose down` (com e sem `-v`).

**Confira:** clone o repositório numa pasta nova, crie o `.env` e rode `docker compose up --build`. Se subir sem você
ajustar nada, a fase está pronta. Teste um endpoint de listagem de produtos com `curl` (veja as rotas em
`HttpApiServer.java`).

**Explique:**

- Por que a imagem da build em duas etapas fica menor?
- O que acontece com os dados do banco se você rodar `docker compose down -v`? E sem o `-v`?
- Como o app encontra o banco? (Dica: o nome `db` no compose e a rede.)

---

## Fase 2: CI com GitHub Actions

**Por que:** CI é uma máquina que, a cada `push` ou pull request, compila e testa o projeto. Quem revisa o código
vê na hora se algo quebrou. É uma das coisas mais pedidas em vagas de DevOps e de desenvolvimento júnior.

**Conceitos:** workflow, evento (`on`), job, step, runner, action, cache.

**Faça:**

- [ ] Crie `.github/workflows/ci.yml` que roda em `push` e `pull_request`: `actions/checkout`, `actions/setup-java`
  (Temurin 21, com cache do Maven) e `mvn -B verify`.
- [ ] Quando eu olhei o repositório não encontrei testes. Confira: sem testes o CI só prova que compila. Escreva
  alguns testes **JUnit** de uma regra de negócio simples, como o cálculo do saldo depois de uma entrada e de uma
  saída de estoque.
- [ ] Adicione um job que faz `docker build` da imagem (sem publicar) para garantir que o `Dockerfile` não quebra.
- [ ] Ponha o selo (badge) do workflow no README.
- [ ] Extra: publicar a imagem no GitHub Container Registry (`ghcr.io`) usando o `GITHUB_TOKEN`, só na branch `main`.

**Confira:** abra um pull request com um teste de propósito quebrado. O check deve ficar vermelho e bloquear a
confiança no merge. Depois corrija e veja ficar verde.

**Explique:**

- Qual a diferença entre CI e CD?
- Onde se guardam senhas e chaves num workflow? (Pesquise "GitHub Actions secrets" e por que **nunca** no código.)
- O que o cache do Maven resolve?

---

## Fase 3: subir na AWS

**Antes de tudo (segurança e custo):**

1. Crie a conta e ative a **autenticação em dois fatores (MFA)** no usuário root. Depois crie um usuário **IAM** para o
   dia a dia e **não use o root** para mexer em recursos.
2. Configure um **alerta de orçamento** (AWS Budgets) logo no começo.
3. Confira em `aws.amazon.com/free` como está o plano gratuito. Quando pesquisei, contas novas recebiam créditos
   (US$ 100 ao abrir e até US$ 100 a mais ao explorar serviços), válidos por até 6 meses, e a conta do plano gratuito
   fecha sozinha quando os créditos acabam ou depois de 6 meses. **Confirme isso na tela, as regras mudam.**
4. Como a conta pode fechar, **guarde tudo como arquivo no repositório** (compose, comandos, anotações). Assim você
   refaz depois.
5. No fim de cada sessão de estudo, **pare ou termine** o que criou. Recurso esquecido ligado gasta crédito.

**Caminho recomendado para aprender (EC2 + Docker Compose):**

- [ ] Crie um **key pair** e guarde o `.pem` fora do repositório.
- [ ] Crie um **Security Group**: SSH (22) **só do seu IP**, e a porta do app (ou 80) para quem precisa acessar. O
  banco (5432) **não** fica aberto para a internet.
- [ ] Lance uma **instância EC2** pequena, de um tipo que apareça como elegível no plano gratuito (Amazon Linux).
- [ ] Entre por SSH, instale o Docker e o plugin do Compose, clone o repositório, crie o `.env` com senhas **novas**
  (não repita a `admin123`) e rode `docker compose up -d`.
- [ ] Acesse o app pelo IP público e teste a API com `curl`.
- [ ] Opcional: front. Rode `npm run build` no `estoque-frontend` e sirva a pasta `dist` com Nginx num container
  (ou no S3, como estudo à parte).

**Depois, para evoluir (uma de cada vez):** banco no **RDS** em vez de container; imagem no **ECR**; domínio e HTTPS;
**CloudWatch** para logs; infraestrutura como código com **Terraform**.

**Confira:** o app responde pelo IP público, você consegue reiniciar o container e os dados continuam. Depois, desligue
tudo e confira o painel de **Billing** para ver o que gastou.

**Explique:**

- O que é um Security Group e por que a porta 22 não fica aberta para o mundo?
- Qual a diferença entre **stop** e **terminate** numa instância EC2?
- Para que serve o IAM e por que não se usa o root no dia a dia?
- O que você mudaria para colocar isso em produção de verdade? (RDS e backups, HTTPS, monitoramento, segredos
  fora do `.env`, mais de uma instância.)

---

## Fase 4: fechar o ciclo

- [ ] Escreva no README do BackEnd uma seção "Como rodar com Docker" e "Como foi para a AWS", com um desenho simples da
  arquitetura (navegador, front, API, banco) e o que **não** ficou pronto.
- [ ] Opcional: fazer o workflow do GitHub Actions publicar a imagem e atualizar o servidor por SSH. Só faça isso
  depois de entender secrets e chaves SSH, é a parte mais fácil de errar.
- [ ] Atualize o seu `perfil.yaml` (Docker, GitHub Actions, AWS no nível que for verdade), reinicie o Radar e
  reclassifique as vagas com `Invoke-RestMethod -Method Post http://localhost:8080/api/perfil/reclassificar`: a trilha
  DevOps e Infra passa a mostrar mais vagas "Quase lá".

## Como contar isso numa entrevista

Um modelo para você adaptar, **só com o que fez de verdade**:

> "Peguei meu projeto de controle de estoque, em Java com PostgreSQL, e coloquei em containers com Docker em duas
> etapas. Criei um pipeline no GitHub Actions que compila, roda os testes e faz o build da imagem a cada pull request,
> e subi numa instância EC2 na AWS com Security Group restrito e MFA na conta. Foi meu primeiro contato com nuvem, e eu
> ainda não usei RDS nem Terraform."

Dizer o que **ainda não** fez passa mais confiança do que fingir. Perguntas que costumam aparecer: `CMD` x
`ENTRYPOINT`, imagem x container, o que é CI/CD, onde ficam as senhas, por que não rodar como root, o que é um Security
Group e como você tornaria isso seguro e escalável.
