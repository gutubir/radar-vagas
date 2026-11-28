import { useCallback, useEffect, useMemo, useState } from 'react'
import { api, faixaEmReais, type Faixa, type LinkBusca, type PerfilInfo, type ResultadoColeta, type Vaga } from './api'
import { PainelVaga } from './PainelVaga'
import { RelatorioSemana } from './RelatorioSemana'
import { ColarVaga } from './ColarVaga'

type Aba = 'vagas' | 'relatorio'

const FAIXAS: { faixa: Faixa; titulo: string; dica: string }[] = [
  { faixa: 'COMBINA', titulo: 'Combinam com você', dica: 'Você tem o que a vaga pede.' },
  { faixa: 'PARCIAL', titulo: 'Quase lá', dica: 'Falta uma ou duas coisas.' },
  { faixa: 'FORA', titulo: 'Fora do seu perfil', dica: 'Servem para o relatório da semana.' },
]

const ROTULO_MODELO = { remoto: 'Remoto', hibrido: 'Híbrido', presencial: 'Presencial' }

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
  return d !== null && d > DIAS_MAXIMOS && v.status !== 'PREPARADA' && v.status !== 'CANDIDATADO'
}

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

export default function App() {
  const [aba, setAba] = useState<Aba>('vagas')
  const [vagas, setVagas] = useState<Vaga[]>([])
  const [selecionada, setSelecionada] = useState<string | null>(null)
  const [busca, setBusca] = useState('')
  const [soHoje, setSoHoje] = useState(false)
  const [mostrarDescartadas, setMostrarDescartadas] = useState(false)
  const [mostrarAntigas, setMostrarAntigas] = useState(false)
  const [foraAberto, setForaAberto] = useState(false)
  const [candidatadasAberto, setCandidatadasAberto] = useState(false)
  const [coleta, setColeta] = useState<ResultadoColeta | null>(null)
  const [coletando, setColetando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [links, setLinks] = useState<LinkBusca[]>([])
  const [perfil, setPerfil] = useState<PerfilInfo | null>(null)
  const [colando, setColando] = useState(false)

  const recarregar = useCallback(async () => {
    try {
      setVagas(await api.vagas())
      setErro(null)
    } catch (e) {
      setErro(`Não consegui falar com o Radar: ${(e as Error).message}. Ele está rodando?`)
    }
  }, [])

  useEffect(() => {
    recarregar()
    api.ultimaColeta().then((c) => c && setColeta(c)).catch(() => {})
    api.links().then(setLinks).catch(() => {})
    api.perfil().then(setPerfil).catch(() => {})
  }, [recarregar])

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

  const visiveis = useMemo(() => {
    const q = busca.trim().toLowerCase()
    return vagas
      .filter((v) => {
        if (v.status === 'CANDIDATADO') return false
        if (!mostrarDescartadas && v.status === 'DESCARTADA') return false
        if (!mostrarAntigas && antiga(v)) return false
        if (soHoje && !hojeSP(v.coletadaEm)) return false
        if (!q) return true
        return [v.titulo, v.empresa, v.cidade, ...v.obrigatorias].join(' ').toLowerCase().includes(q)
      })
      .sort((a, b) => dataParaOrdem(b) - dataParaOrdem(a))
  }, [vagas, busca, soHoje, mostrarDescartadas, mostrarAntigas])
  const qtdAntigas = vagas.filter((v) => antiga(v) && v.status !== 'DESCARTADA').length

  /** Quem já recebeu sua candidatura sai das faixas e fica nesta lista, a mais recente primeiro. */
  const candidatadas = vagas
    .filter((v) => v.status === 'CANDIDATADO')
    .sort((a, b) => dataParaOrdem(b) - dataParaOrdem(a))
  const porFaixa = (f: Faixa) => visiveis.filter((v) => (v.faixa ?? 'PARCIAL') === f)
  const combinamHoje = vagas.filter((v) => v.faixa === 'COMBINA' && hojeSP(v.coletadaEm) && v.status !== 'DESCARTADA').length
  const vagaAtual = vagas.find((v) => v.id === selecionada) ?? null

  function linha(v: Vaga) {
    return (
      <li key={v.id}>
        <button
          className={`linha ${selecionada === v.id ? 'sel' : ''} st-${v.status.toLowerCase()}`}
          onClick={() => setSelecionada(v.id)}
        >
          <span className="linha-titulo">{v.titulo}</span>
          <span className="linha-meta">
            {v.empresa || 'Empresa não informada'}
            {' / '}
            {v.modelo === 'remoto' ? 'Remoto' : `${ROTULO_MODELO[v.modelo]} em ${v.cidade || '?'}`}
            {' / '}
            {v.fonte}
          </span>
          <IdadeVaga publicadaEm={v.publicadaEm} coletadaEm={v.coletadaEm} />
          <span className="linha-salario">
            {faixaEmReais(v.salario)}
            {v.salario.informado ? ' (informado na vaga)' : ` (estimativa ${v.salario.nivel.toLowerCase()})`}
          </span>
          {v.faltando.length > 0 && (
            <span className="linha-falta">Falta: {v.faltando.join(', ')}</span>
          )}
          {v.status !== 'NOVA' && <span className={`selo selo-${v.status.toLowerCase()}`}>{rotuloStatus(v.status)}</span>}
        </button>
      </li>
    )
  }

  function aoMudarVaga(v: Vaga) {
    setVagas((todas) => todas.map((x) => (x.id === v.id ? v : x)))
  }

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
          <button className="btn secundario" onClick={() => setColando(true)}>
            Colar vaga
          </button>
          <button className="btn primario" onClick={buscarAgora} disabled={coletando}>
            {coletando ? 'Buscando…' : 'Buscar vagas agora'}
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
            <div className="abertura">
              <h1>
                {combinamHoje === 0
                  ? 'Nenhuma vaga nova combinando hoje.'
                  : combinamHoje === 1
                    ? 'Uma vaga nova combina com você hoje.'
                    : `${combinamHoje} vagas novas combinam com você hoje.`}
              </h1>
              <FontesStatus coleta={coleta} ia={perfil?.iaDisponivel} google={perfil?.googleConfigurado} />
            </div>

            <div className="filtros">
              <input
                type="search"
                placeholder="Filtrar por cargo, empresa, cidade ou tecnologia"
                value={busca}
                onChange={(e) => setBusca(e.target.value)}
                aria-label="Filtrar vagas"
              />
              <label>
                <input type="checkbox" checked={soHoje} onChange={(e) => setSoHoje(e.target.checked)} /> Só de hoje
              </label>
              <label>
                <input
                  type="checkbox"
                  checked={mostrarDescartadas}
                  onChange={(e) => setMostrarDescartadas(e.target.checked)}
                />{' '}
                Mostrar descartadas
              </label>
              {qtdAntigas > 0 && (
                <label>
                  <input type="checkbox" checked={mostrarAntigas} onChange={(e) => setMostrarAntigas(e.target.checked)} />{' '}
                  Mostrar {qtdAntigas === 1 ? 'a vaga' : `as ${qtdAntigas} vagas`} com mais de {DIAS_MAXIMOS} dias
                </label>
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
                        {faixa === 'COMBINA'
                          ? 'Nada por aqui ainda. Clique em “Buscar vagas agora” ou cole uma vaga que você achou.'
                          : 'Nenhuma vaga nesta faixa.'}
                      </p>
                    ) : (
                      <ul className="linhas">
                        {lista.map(linha)}
                      </ul>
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
                  <p>Saem das listas acima quando você marca “Candidatado”.</p>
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
                {links.map((l) => (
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
              />
            ) : (
              <div className="painel-vazio">
                <p>Escolha uma vaga na lista para ver os detalhes e preparar a candidatura.</p>
              </div>
            )}
          </aside>
        </main>
      ) : (
        <RelatorioSemana />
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
  return { NOVA: 'Nova', PREPARADA: 'Preparada', CANDIDATADO: 'Candidatei', DESCARTADA: 'Descartada' }[s]
}

function FontesStatus({ coleta, ia, google }: { coleta: ResultadoColeta | null; ia?: boolean; google?: boolean }) {
  const quando = coleta
    ? new Date(coleta.quando).toLocaleString('pt-BR', { dateStyle: 'short', timeStyle: 'short' })
    : null
  return (
    <p className="fontes">
      {coleta ? (
        <>
          Última busca {quando}:{' '}
          {Object.entries(coleta.encontradasPorFonte).map(([f, n]) => (
            <span key={f} className="fonte ok">
              {f} {n} vagas
            </span>
          ))}
          {Object.entries(coleta.erros).map(([f, msg]) => (
            <span key={f} className="fonte falhou" title={msg}>
              {f} falhou
            </span>
          ))}
        </>
      ) : (
        'Nenhuma busca feita desde que o Radar abriu.'
      )}
      {ia === false && (
        <span className="fonte falhou" title="Crie o arquivo .env com ANTHROPIC_API_KEY=... na pasta do projeto">
          IA desligada
        </span>
      )}
      {google === false && (
        <span className="fonte falhou" title="Crie a chave do JSearch no RapidAPI e coloque JSEARCH_API_KEY=... no .env">
          Google (LinkedIn/Indeed) desligado
        </span>
      )}
    </p>
  )
}
