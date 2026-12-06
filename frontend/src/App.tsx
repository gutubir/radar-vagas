import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  api,
  emCandidatura,
  faixaEmReais,
  foraDaBusca,
  textoFalta,
  type Faixa,
  type LinkBusca,
  type PerfilInfo,
  type ResultadoColeta,
  type Trilha,
  type Vaga,
} from './api'
import { PainelVaga } from './PainelVaga'
import { RelatorioSemana } from './RelatorioSemana'
import { ColarVaga } from './ColarVaga'

type Aba = 'vagas' | 'relatorio'
type Local = 'todos' | 'remoto' | 'floripa' | 'gringas'
type Ordem = 'data' | 'salario'

const FAIXAS: { faixa: Faixa; titulo: string; dica: string }[] = [
  { faixa: 'COMBINA', titulo: 'Combinam com você', dica: 'Você tem o que a vaga pede.' },
  { faixa: 'PARCIAL', titulo: 'Quase lá', dica: 'Falta uma ou duas coisas.' },
  { faixa: 'FORA', titulo: 'Fora do seu perfil', dica: 'Servem para o relatório da semana.' },
]

const ROTULO_MODELO = { remoto: 'Remoto', hibrido: 'Híbrido', presencial: 'Presencial', exterior: 'Remoto no exterior' }

/** De quanto em quanto tempo a tela confere se chegou vaga nova. */
const INTERVALO_ATUALIZAR_MS = 30_000
const CHAVE_VISITA = 'radar.ultimaVisita'

function hojeSP(iso: string) {
  const fmt = (d: Date) => d.toLocaleDateString('pt-BR', { timeZone: 'America/Sao_Paulo' })
  return fmt(new Date(iso)) === fmt(new Date())
}

/** Mesmo limite da coleta: anúncio mais velho que isso costuma estar esquecido aberto. */
const DIAS_MAXIMOS = 60
/** A partir daqui a vaga ganha aviso para conferir se ainda está aberta. */
const DIAS_AVISO = 30

function diasDesde(iso: string | null): number | null {
  if (!iso) return null
  return Math.max(0, Math.floor((Date.now() - new Date(iso).getTime()) / 86_400_000))
}

function rotuloIdade(dias: number | null) {
  if (dias === null) return 'Data de publicação não informada'
  if (dias === 0) return 'Publicada hoje'
  if (dias === 1) return 'Publicada ontem'
  return `Publicada há ${dias} dias`
}

/** Mais nova primeiro; sem data, vale o dia em que o Radar achou. */
function dataParaOrdem(v: Vaga) {
  return new Date(v.publicadaEm ?? v.coletadaEm).getTime()
}

/** Vaga que você já preparou ou em que já se candidatou nunca some por idade. */
function antiga(v: Vaga) {
  // sem data de publicação, conta desde que o Radar achou a vaga
  const d = diasDesde(v.publicadaEm ?? v.coletadaEm)
  return d !== null && d > DIAS_MAXIMOS && v.status !== 'PREPARADA' && !emCandidatura(v.status)
}

const CIDADES_FLORIPA = ['florianopolis', 'sao jose', 'palhoca', 'biguacu', 'santo amaro da imperatriz']
const semAcento = (s: string) => s.normalize('NFD').replace(/\p{M}/gu, '').toLowerCase().trim()
const naGrandeFloripa = (v: Vaga) => v.modelo !== 'remoto' && CIDADES_FLORIPA.includes(semAcento(v.cidade ?? ''))

const dataCurta = (iso: string) => new Date(iso).toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' })

function IdadeVaga({ publicadaEm, coletadaEm }: { publicadaEm: string | null; coletadaEm: string }) {
  if (!publicadaEm) {
    const achada = diasDesde(coletadaEm) ?? 0
    return (
      <span className="linha-idade sem-data">
        Data de publicação não informada · encontrada {achada === 0 ? 'hoje' : achada === 1 ? 'ontem' : `há ${achada} dias`}
      </span>
    )
  }
  const dias = diasDesde(publicadaEm)
  const velha = dias !== null && dias > DIAS_AVISO
  return (
    <span className={`linha-idade ${velha ? 'velha' : ''}`}>
      {rotuloIdade(dias)}
      {velha && ' · confira se ainda está aberta'}
    </span>
  )
}

/** Vaga aberta que vale uma candidatura: combina ou está quase lá, sem situação e sem ser velha. */
function paraAplicarVaga(v: Vaga) {
  return (
    (v.faixa === 'COMBINA' || v.faixa === 'PARCIAL') &&
    v.modelo !== 'exterior' &&
    !emCandidatura(v.status) &&
    !foraDaBusca(v.status) &&
    !antiga(v)
  )
}

const CHAVE_TEMA = 'radar.tema'
type Tema = 'claro' | 'escuro'

function temaAtual(): Tema {
  return document.documentElement.getAttribute('data-tema') === 'escuro' ? 'escuro' : 'claro'
}

const CHAVE_TRILHA = 'radar.trilha'
const TRILHAS: { trilha: Trilha; titulo: string }[] = [
  { trilha: 'dev', titulo: 'Desenvolvimento, QA e dados' },
  { trilha: 'devops', titulo: 'DevOps e Infra' },
]

/** Lê a visita anterior e já marca esta como a última, uma vez por carregamento da página. */
function lerVisitaAnterior(): number | null {
  const antes = Number(localStorage.getItem(CHAVE_VISITA)) || null
  localStorage.setItem(CHAVE_VISITA, String(Date.now()))
  return antes
}

export default function App() {
  const [tema, setTema] = useState<Tema>(temaAtual)
  const [aba, setAba] = useState<Aba>('vagas')
  const [todas, setTodas] = useState<Vaga[]>([])
  const [trilha, setTrilha] = useState<Trilha>(() => (localStorage.getItem(CHAVE_TRILHA) === 'devops' ? 'devops' : 'dev'))
  /** As trilhas nunca se misturam: a tela só trabalha com as vagas da trilha aberta. */
  const vagas = useMemo(() => todas.filter((v) => (v.trilha ?? 'dev') === trilha), [todas, trilha])
  const [selecionada, setSelecionada] = useState<string | null>(null)
  const [busca, setBusca] = useState('')
  const [soHoje, setSoHoje] = useState(false)
  const [soNovas, setSoNovas] = useState(false)
  const [local, setLocal] = useState<Local>('todos')
  const [fonte, setFonte] = useState('')
  const [ordem, setOrdem] = useState<Ordem>('data')
  const [mostrarDescartadas, setMostrarDescartadas] = useState(false)
  const [mostrarAntigas, setMostrarAntigas] = useState(false)
  const [foraAberto, setForaAberto] = useState(false)
  const [candidatadasAberto, setCandidatadasAberto] = useState(false)
  const [coleta, setColeta] = useState<ResultadoColeta | null>(null)
  const [coletando, setColetando] = useState(false)
  const [coletandoSozinho, setColetandoSozinho] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [links, setLinks] = useState<LinkBusca[]>([])
  const [perfil, setPerfil] = useState<PerfilInfo | null>(null)
  const [colando, setColando] = useState(false)
  const [visitaAnterior] = useState(lerVisitaAnterior)
  const [vistas, setVistas] = useState<Set<string>>(() => new Set())
  /** Vaga aberta no site: ao voltar para o Radar, perguntamos se você se candidatou. */
  const abertaNoSite = useRef<{ id: string; quando: number } | null>(null)
  const [perguntarSobre, setPerguntarSobre] = useState<string | null>(null)
  const [desfazer, setDesfazer] = useState<{ id: string; titulo: string; anterior: Vaga['status'] } | null>(null)
  const tempoDesfazer = useRef<ReturnType<typeof setTimeout>>(undefined)
  const versao = useRef<string | null>(null)

  const recarregar = useCallback(async () => {
    try {
      setTodas(await api.vagas())
      setErro(null)
    } catch (e) {
      setErro(`Não consegui falar com o Radar: ${(e as Error).message}. Ele está rodando?`)
    }
  }, [])

  /** Recarrega a lista quando chega vaga nova, inclusive de busca que começou sozinha. */
  const conferirNovidades = useCallback(async () => {
    try {
      const v = await api.versao()
      setColetandoSozinho(v.coletando)
      if (versao.current !== null && versao.current !== v.versao) {
        await recarregar()
        api.ultimaColeta().then((c) => c && setColeta(c)).catch(() => {})
      }
      versao.current = v.versao
    } catch {
      /* Radar fora do ar: o aviso aparece no próximo recarregamento */
    }
  }, [recarregar])

  useEffect(() => {
    recarregar()
    conferirNovidades()
    api.ultimaColeta().then((c) => c && setColeta(c)).catch(() => {})
    api.links().then(setLinks).catch(() => {})
    api.perfil().then(setPerfil).catch(() => {})
  }, [recarregar, conferirNovidades])

  useEffect(() => {
    const t = setInterval(() => {
      if (document.visibilityState === 'visible') conferirNovidades()
    }, INTERVALO_ATUALIZAR_MS)
    return () => clearInterval(t)
  }, [conferirNovidades])

  useEffect(() => {
    function aoVoltar() {
      if (document.visibilityState !== 'visible') return
      conferirNovidades()
      const aberta = abertaNoSite.current
      // só pergunta se você passou um tempo no site da vaga
      if (aberta && Date.now() - aberta.quando > 5_000) {
        abertaNoSite.current = null
        setPerguntarSobre(aberta.id)
      }
    }
    window.addEventListener('focus', aoVoltar)
    document.addEventListener('visibilitychange', aoVoltar)
    return () => {
      window.removeEventListener('focus', aoVoltar)
      document.removeEventListener('visibilitychange', aoVoltar)
    }
  }, [conferirNovidades])

  async function buscarAgora() {
    setColetando(true)
    try {
      setColeta(await api.coletar())
      await recarregar()
    } catch (e) {
      setErro((e as Error).message)
    } finally {
      setColetando(false)
    }
  }

  /** Chegou desde a sua última visita e você ainda não abriu. */
  const ehNova = useCallback(
    (v: Vaga) =>
      visitaAnterior !== null &&
      v.status === 'NOVA' &&
      new Date(v.coletadaEm).getTime() > visitaAnterior &&
      !vistas.has(v.id),
    [visitaAnterior, vistas],
  )

  const fontes = useMemo(() => [...new Set(vagas.map((v) => v.fonte))].sort(), [vagas])

  const visiveis = useMemo(() => {
    const q = busca.trim().toLowerCase()
    return vagas
      .filter((v) => {
        if (emCandidatura(v.status)) return false
        if (!mostrarDescartadas && foraDaBusca(v.status)) return false
        if (!mostrarAntigas && antiga(v)) return false
        if (soHoje && !hojeSP(v.coletadaEm)) return false
        if (soNovas && !ehNova(v)) return false
        // vagas gringas ficam só no atalho delas, fora da lista principal
        if ((local === 'gringas') !== (v.modelo === 'exterior')) return false
        if (local === 'remoto' && v.modelo !== 'remoto') return false
        if (local === 'floripa' && !naGrandeFloripa(v)) return false
        if (fonte && v.fonte !== fonte && !v.tambemEm.some((o) => o.fonte === fonte)) return false
        if (!q) return true
        return [v.titulo, v.empresa, v.cidade, ...v.obrigatorias].join(' ').toLowerCase().includes(q)
      })
      .sort((a, b) =>
        ordem === 'salario'
          ? b.salario.max - a.salario.max || dataParaOrdem(b) - dataParaOrdem(a)
          : dataParaOrdem(b) - dataParaOrdem(a),
      )
  }, [vagas, busca, soHoje, soNovas, local, fonte, ordem, mostrarDescartadas, mostrarAntigas, ehNova])
  const qtdAntigas = vagas.filter((v) => antiga(v) && !foraDaBusca(v.status)).length
  const qtdNovas = vagas.filter((v) => ehNova(v) && !antiga(v)).length

  /** Quem já recebeu sua candidatura sai das faixas e fica nesta lista, a mais recente primeiro. */
  const candidatadas = vagas
    .filter((v) => emCandidatura(v.status))
    .sort((a, b) => new Date(b.etapaDesde ?? 0).getTime() - new Date(a.etapaDesde ?? 0).getTime() || dataParaOrdem(b) - dataParaOrdem(a))
  const porFaixa = (f: Faixa) => visiveis.filter((v) => (v.faixa ?? 'PARCIAL') === f)
  const combinamHoje = vagas.filter((v) => v.faixa === 'COMBINA' && hojeSP(v.coletadaEm) && !foraDaBusca(v.status)).length
  const paraAplicar = vagas.filter(paraAplicarVaga).length
  const aplicarPorTrilha = (t: Trilha) => todas.filter((v) => (v.trilha ?? 'dev') === t && paraAplicarVaga(v)).length
  const vagaAtual = vagas.find((v) => v.id === selecionada) ?? null
  const vagaPergunta = vagas.find((v) => v.id === perguntarSobre && !emCandidatura(v.status)) ?? null
  const filtrando = local !== 'todos' || fonte !== '' || soNovas || soHoje || busca.trim() !== ''

  function abrir(v: Vaga) {
    setSelecionada(v.id)
    setVistas((s) => (s.has(v.id) ? s : new Set(s).add(v.id)))
  }

  function linha(v: Vaga) {
    const nova = ehNova(v)
    return (
      <li key={v.id} className="item-linha">
        {!emCandidatura(v.status) && (
          <button
            className="marcar-candidatei"
            onClick={() => marcarCandidatei(v)}
            title="Marcar como candidatei"
            aria-label={`Marcar como candidatei: ${v.titulo}`}
          >
            ✓
          </button>
        )}
        <button
          className={`linha ${selecionada === v.id ? 'sel' : ''} st-${v.status.toLowerCase()}`}
          onClick={() => abrir(v)}
        >
          <span className="linha-titulo">
            {nova && <span className="selo-nova">Nova</span>}
            {v.titulo}
          </span>
          <span className="linha-meta">
            {v.empresa || 'Empresa não informada'}
            {' / '}
            {v.modelo === 'remoto' || v.modelo === 'exterior'
              ? ROTULO_MODELO[v.modelo]
              : `${ROTULO_MODELO[v.modelo]} em ${v.cidade || '?'}`}
            {' / '}
            {[v.fonte, ...v.tambemEm.map((o) => o.fonte)].filter((f, i, a) => a.indexOf(f) === i).join(', ')}
          </span>
          <IdadeVaga publicadaEm={v.publicadaEm} coletadaEm={v.coletadaEm} />
          <span className="linha-salario">
            {faixaEmReais(v.salario)}
            {v.salario.informado ? ' (informado na vaga)' : ` (estimativa ${v.salario.nivel.toLowerCase()})`}
          </span>
          {textoFalta(v) && <span className="linha-falta">{textoFalta(v)}</span>}
          {v.status !== 'NOVA' && (
            <span className={`selo selo-${v.status.toLowerCase()}`}>
              {rotuloStatus(v.status)}
              {emCandidatura(v.status) && v.etapaDesde && ` · ${dataCurta(v.etapaDesde)}`}
            </span>
          )}
        </button>
      </li>
    )
  }

  function aoMudarVaga(v: Vaga) {
    setTodas((lista) => lista.map((x) => (x.id === v.id ? v : x)))
  }

  function mudarTrilha(t: Trilha) {
    setTrilha(t)
    localStorage.setItem(CHAVE_TRILHA, t)
    setSelecionada(null)
  }

  /** Um clique na lista (ou no painel): a vaga vai para "Já me candidatei". Dá para desfazer por alguns segundos. */
  async function marcarCandidatei(v: Vaga) {
    const anterior = v.status
    try {
      aoMudarVaga(await api.status(v.id, 'CANDIDATADO'))
      clearTimeout(tempoDesfazer.current)
      setDesfazer({ id: v.id, titulo: v.titulo, anterior })
      tempoDesfazer.current = setTimeout(() => setDesfazer(null), 8_000)
    } catch (e) {
      setErro((e as Error).message)
    }
  }

  async function desfazerCandidatei() {
    const d = desfazer
    setDesfazer(null)
    clearTimeout(tempoDesfazer.current)
    if (!d) return
    try {
      aoMudarVaga(await api.status(d.id, d.anterior))
    } catch (e) {
      setErro((e as Error).message)
    }
  }

  async function responderCandidatura(sim: boolean) {
    const v = vagaPergunta
    setPerguntarSobre(null)
    if (!sim || !v) return
    try {
      aoMudarVaga(await api.status(v.id, 'CANDIDATADO'))
    } catch (e) {
      setErro((e as Error).message)
    }
  }

  const buscando = coletando || coletandoSozinho

  return (
    <div className="app">
      <header className="topo">
        <div className="marca">
          <svg viewBox="0 0 32 32" aria-hidden="true" className="marca-icone">
            <circle cx="16" cy="16" r="14" />
            <circle cx="16" cy="16" r="9" className="anel" />
            <circle cx="16" cy="16" r="3" className="centro" />
          </svg>
          <span>Radar de Vagas</span>
        </div>
        <nav className="abas" aria-label="Seções">
          <button className={aba === 'vagas' ? 'ativa' : ''} onClick={() => setAba('vagas')}>
            Vagas
          </button>
          <button className={aba === 'relatorio' ? 'ativa' : ''} onClick={() => setAba('relatorio')}>
            Relatório da semana
          </button>
        </nav>
        <div className="acoes-topo">
          <button
            className="btn secundario"
            aria-pressed={tema === 'escuro'}
            onClick={() => {
              const novo: Tema = tema === 'escuro' ? 'claro' : 'escuro'
              document.documentElement.setAttribute('data-tema', novo)
              localStorage.setItem(CHAVE_TEMA, novo)
              setTema(novo)
            }}
          >
            {tema === 'escuro' ? 'Modo claro' : 'Modo escuro'}
          </button>
          <button className="btn secundario" onClick={() => setColando(true)}>
            Colar vaga
          </button>
          <button className="btn primario" onClick={buscarAgora} disabled={buscando}>
            {buscando ? 'Buscando…' : 'Buscar vagas agora'}
          </button>
        </div>
      </header>

      {erro && (
        <div className="faixa-erro" role="alert">
          {erro}
        </div>
      )}

      {aba === 'vagas' ? (
        <main className="mesa">
          <section className="coluna-lista">
            <div className="trilhas" role="group" aria-label="Trilha de vagas">
              {TRILHAS.map(({ trilha: t, titulo }) => (
                <button
                  key={t}
                  className={`trilha ${trilha === t ? 'ligada' : ''}`}
                  aria-pressed={trilha === t}
                  onClick={() => mudarTrilha(t)}
                >
                  {titulo} <span className="contagem">{aplicarPorTrilha(t)}</span>
                </button>
              ))}
            </div>
            <div className="abertura">
              <h1>
                {trilha === 'devops'
                  ? 'Trilha DevOps e Infra'
                  : combinamHoje === 0
                  ? 'Nenhuma vaga nova combinando hoje.'
                  : combinamHoje === 1
                    ? 'Uma vaga nova combina com você hoje.'
                    : `${combinamHoje} vagas novas combinam com você hoje.`}
              </h1>
              {trilha === 'devops' && (
                <p className="nota trilha-nota">
                  Vagas júnior de DevOps, cloud e infraestrutura. Ficam separadas das de desenvolvimento e não geram
                  aviso no celular.
                </p>
              )}
              {qtdNovas > 0 && (
                <p className="novidades">
                  <span className="selo-nova">{qtdNovas}</span>
                  {qtdNovas === 1 ? 'vaga chegou' : 'vagas chegaram'} desde a sua última visita.{' '}
                  <button className="link" onClick={() => setSoNovas(!soNovas)} aria-pressed={soNovas}>
                    {soNovas ? 'Mostrar todas' : 'Ver só as novas'}
                  </button>
                </p>
              )}
              <FontesStatus
                coleta={coleta}
                paraAplicar={paraAplicar}
                ia={perfil?.iaDisponivel}
                google={perfil?.googleConfigurado}
              />
            </div>

            <div className="filtros">
              <input
                type="search"
                placeholder="Filtrar por cargo, empresa, cidade ou tecnologia"
                value={busca}
                onChange={(e) => setBusca(e.target.value)}
                aria-label="Filtrar vagas"
              />
              <div className="atalhos" role="group" aria-label="Onde">
                {(
                  [
                    ['todos', 'Todas'],
                    ['remoto', 'Só remoto'],
                    ['floripa', 'Só Grande Floripa'],
                    ['gringas', '🌎 Gringas'],
                  ] as [Local, string][]
                ).map(([valor, rotulo]) => (
                  <button
                    key={valor}
                    className={`atalho ${local === valor ? 'ligado' : ''}`}
                    aria-pressed={local === valor}
                    onClick={() => setLocal(valor)}
                  >
                    {rotulo}
                  </button>
                ))}
              </div>
              <label>
                Site{' '}
                <select value={fonte} onChange={(e) => setFonte(e.target.value)}>
                  <option value="">Todos</option>
                  {fontes.map((f) => (
                    <option key={f} value={f}>
                      {f}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Ordenar por{' '}
                <select value={ordem} onChange={(e) => setOrdem(e.target.value as Ordem)}>
                  <option value="data">Mais recentes</option>
                  <option value="salario">Maior salário</option>
                </select>
              </label>
              <label>
                <input type="checkbox" checked={soHoje} onChange={(e) => setSoHoje(e.target.checked)} /> Só de hoje
              </label>
              <label>
                <input
                  type="checkbox"
                  checked={mostrarDescartadas}
                  onChange={(e) => setMostrarDescartadas(e.target.checked)}
                />{' '}
                Mostrar descartadas e encerradas
              </label>
              {qtdAntigas > 0 && (
                <label>
                  <input type="checkbox" checked={mostrarAntigas} onChange={(e) => setMostrarAntigas(e.target.checked)} />{' '}
                  Mostrar {qtdAntigas === 1 ? 'a vaga' : `as ${qtdAntigas} vagas`} com mais de {DIAS_MAXIMOS} dias
                </label>
              )}
              {filtrando && (
                <button
                  className="link"
                  onClick={() => {
                    setLocal('todos')
                    setFonte('')
                    setSoNovas(false)
                    setSoHoje(false)
                    setBusca('')
                  }}
                >
                  Limpar filtros
                </button>
              )}
            </div>

            {FAIXAS.map(({ faixa, titulo, dica }) => {
              const lista = porFaixa(faixa)
              const recolhida = faixa === 'FORA' && !foraAberto
              return (
                <section key={faixa} className={`raia raia-${faixa.toLowerCase()}`}>
                  <header className="raia-cabeca">
                    <h2>
                      {titulo} <span className="contagem">{lista.length}</span>
                    </h2>
                    <p>{dica}</p>
                    {faixa === 'FORA' && (
                      <button className="link" onClick={() => setForaAberto(!foraAberto)} aria-expanded={foraAberto}>
                        {foraAberto ? 'Esconder' : 'Mostrar'}
                      </button>
                    )}
                  </header>
                  {!recolhida &&
                    (lista.length === 0 ? (
                      <p className="vazio">
                        {filtrando
                          ? 'Nenhuma vaga desta faixa com esses filtros.'
                          : faixa === 'COMBINA'
                            ? 'Nada por aqui ainda. Clique em “Buscar vagas agora” ou cole uma vaga que você achou.'
                            : 'Nenhuma vaga nesta faixa.'}
                      </p>
                    ) : (
                      <ul className="linhas">{lista.map(linha)}</ul>
                    ))}
                </section>
              )
            })}

            {candidatadas.length > 0 && (
              <section className="raia raia-candidatado">
                <header className="raia-cabeca">
                  <h2>
                    Já me candidatei <span className="contagem">{candidatadas.length}</span>
                  </h2>
                  <p>Mude a situação da vaga a cada etapa: teste, entrevista, proposta ou recusa.</p>
                  <button
                    className="link"
                    onClick={() => setCandidatadasAberto(!candidatadasAberto)}
                    aria-expanded={candidatadasAberto}
                  >
                    {candidatadasAberto ? 'Esconder' : 'Mostrar'}
                  </button>
                </header>
                {candidatadasAberto && <ul className="linhas">{candidatadas.map(linha)}</ul>}
              </section>
            )}

            <section className="buscar-fora">
              <h2>Buscar nos outros sites</h2>
              <p>
                LinkedIn e Indeed não deixam a busca automática. Abra a busca já filtrada, e quando achar uma vaga boa,
                use “Colar vaga”.
              </p>
              <ul>
                {links.filter((l) => (l.trilha ?? 'dev') === trilha).map((l) => (
                  <li key={l.url}>
                    <a href={l.url} target="_blank" rel="noreferrer">
                      {l.rotulo}
                    </a>
                  </li>
                ))}
              </ul>
            </section>
          </section>

          <aside className="coluna-painel" aria-live="polite">
            {vagaAtual ? (
              <PainelVaga
                key={vagaAtual.id}
                vaga={vagaAtual}
                iaDisponivel={!!perfil?.iaDisponivel}
                contato={perfil?.perfil.contato ?? null}
                onMudou={aoMudarVaga}
                onAbriuSite={() => {
                  if (!emCandidatura(vagaAtual.status)) abertaNoSite.current = { id: vagaAtual.id, quando: Date.now() }
                }}
              />
            ) : (
              <div className="painel-vazio">
                <p>Escolha uma vaga na lista para ver os detalhes e preparar a candidatura.</p>
              </div>
            )}
          </aside>
        </main>
      ) : (
        <RelatorioSemana trilha={trilha} />
      )}

      {vagaPergunta && (
        <div className="pergunta-candidatura" role="dialog" aria-label="Você se candidatou?">
          <p>
            Você se candidatou para <strong>{vagaPergunta.titulo}</strong>
            {vagaPergunta.empresa ? ` na ${vagaPergunta.empresa}` : ''}?
          </p>
          <div className="pergunta-botoes">
            <button className="btn primario" onClick={() => responderCandidatura(true)}>
              Sim, me candidatei
            </button>
            <button className="btn secundario" onClick={() => responderCandidatura(false)}>
              Ainda não
            </button>
          </div>
        </div>
      )}

      {desfazer && !vagaPergunta && (
        <div className="aviso-desfazer" role="status">
          <span>
            Marquei <strong>{desfazer.titulo}</strong> como candidatei.
          </span>
          <button className="link" onClick={desfazerCandidatei}>
            Desfazer
          </button>
        </div>
      )}

      {colando && (
        <ColarVaga
          onFechar={() => setColando(false)}
          onImportada={async (v) => {
            setColando(false)
            await recarregar()
            setAba('vagas')
            setSelecionada(v.id)
          }}
        />
      )}
    </div>
  )
}

export function rotuloStatus(s: Vaga['status']) {
  return {
    NOVA: 'Nova',
    PREPARADA: 'Preparada',
    CANDIDATADO: 'Candidatei',
    TESTE: 'Teste técnico',
    ENTREVISTA: 'Entrevista',
    PROPOSTA: 'Proposta',
    RECUSADO: 'Recusado',
    DESCARTADA: 'Descartada',
    ENCERRADA: 'Encerrada',
  }[s]
}

/**
 * Só o essencial: quantas vagas esperam por você e quando foi a última busca. De onde veio cada vaga fica escondido
 * atrás de "Mostrar origem das vagas". Só uma fonte que falhou continua aparecendo, porque pede atenção.
 */
function FontesStatus({
  coleta,
  paraAplicar,
  ia,
  google,
}: {
  coleta: ResultadoColeta | null
  paraAplicar: number
  ia?: boolean
  google?: boolean
}) {
  const [aberto, setAberto] = useState(false)
  const quando = coleta
    ? new Date(coleta.quando).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
    : null
  const falhas = coleta ? Object.entries(coleta.erros) : []
  return (
    <div className="fontes">
      <p className="fontes-resumo">
        <strong>{paraAplicar}</strong> {paraAplicar === 1 ? 'vaga para você aplicar' : 'vagas para você aplicar'}
        {' · '}
        {coleta ? `última busca ${quando}` : 'nenhuma busca feita desde que o Radar abriu'}
        {falhas.length > 0 && (
          <span className="fonte falhou" title={falhas.map(([f, msg]) => `${f}: ${msg}`).join('\n')}>
            {falhas.length === 1 ? `${falhas[0][0]} falhou` : `${falhas.length} fontes falharam`}
          </span>
        )}
        {coleta && (
          <button className="link" onClick={() => setAberto(!aberto)} aria-expanded={aberto}>
            {aberto ? 'Esconder origem das vagas' : 'Mostrar origem das vagas'}
          </button>
        )}
      </p>
      {aberto && coleta && (
        <p className="fontes-detalhe">
          {Object.entries(coleta.encontradasPorFonte).map(([f, n]) => (
            <span key={f} className="fonte ok">
              {f} {n} vagas
            </span>
          ))}
          {falhas.map(([f, msg]) => (
            <span key={f} className="fonte falhou" title={msg}>
              {f} falhou
            </span>
          ))}
          {ia === false && (
            <span className="fonte falhou" title="Crie o arquivo .env com ANTHROPIC_API_KEY=... na pasta do projeto">
              IA desligada
            </span>
          )}
          {google === false && (
            <span
              className="fonte falhou"
              title="Crie a chave do JSearch no RapidAPI e coloque JSEARCH_API_KEY=... no .env"
            >
              Google (LinkedIn/Indeed) desligado
            </span>
          )}
        </p>
      )}
    </div>
  )
}
