import { useEffect, useState } from 'react'
import {
  api,
  emCandidatura,
  emReais,
  faixaEmReais,
  type EmailCandidatura,
  type EscolhaGupy,
  type Etapa,
  type Preparo,
  type Resposta,
  type ResumoEntrevista,
  type Status,
  type Vaga,
} from './api'
import { rotuloStatus } from './App'

interface Props {
  vaga: Vaga
  iaDisponivel: boolean
  contato: { github: string | null; linkedin: string | null } | null
  onMudou: (v: Vaga) => void
  /** Ao voltar do site da vaga, o Radar pergunta se você se candidatou. */
  onAbriuSite: () => void
}

const STATUS: Status[] = ['NOVA', 'PREPARADA', 'CANDIDATADO', 'TESTE', 'ENTREVISTA', 'PROPOSTA', 'RECUSADO', 'DESCARTADA', 'ENCERRADA']

const dataLonga = (iso: string) =>
  new Date(iso).toLocaleDateString('pt-BR', { day: '2-digit', month: 'short', year: 'numeric' })

export function PainelVaga({ vaga, iaDisponivel, contato, onMudou, onAbriuSite }: Props) {
  const [preparo, setPreparo] = useState<Preparo | null>(null)
  const [preparando, setPreparando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [pergunta, setPergunta] = useState('')
  const [perguntando, setPerguntando] = useState(false)
  const [descricaoAberta, setDescricaoAberta] = useState(false)
  const [gupy, setGupy] = useState<EscolhaGupy[]>([])
  const [salvo, setSalvo] = useState<string | null>(null)
  const [etapas, setEtapas] = useState<Etapa[]>([])
  const [cola, setCola] = useState<ResumoEntrevista | null>(null)

  useEffect(() => {
    setCola(null)
    if (vaga.status !== 'ENTREVISTA') return
    api.entrevista(vaga.id).then(setCola).catch(() => {})
  }, [vaga.id, vaga.status])

  useEffect(() => {
    api
      .detalhe(vaga.id)
      .then((d) => {
        setPreparo(d.preparo)
        setGupy(d.gupy ?? [])
        setEtapas(d.etapas ?? [])
      })
      .catch(() => {})
  }, [vaga.id])

  async function salvarPdf() {
    setErro(null)
    try {
      setSalvo((await api.salvarPdf(vaga.id)).arquivo)
    } catch (e) {
      setErro((e as Error).message)
    }
  }

  async function abrirPasta() {
    try {
      await api.abrirPasta(vaga.id)
    } catch (e) {
      setErro((e as Error).message)
    }
  }

  async function preparar() {
    setPreparando(true)
    setErro(null)
    try {
      setPreparo(await api.preparar(vaga.id))
      if (vaga.status === 'NOVA') onMudou({ ...vaga, status: 'PREPARADA' })
    } catch (e) {
      setErro((e as Error).message)
    } finally {
      setPreparando(false)
    }
  }

  async function mudarStatus(s: Status) {
    try {
      onMudou(await api.status(vaga.id, s))
      if (s !== vaga.status) setEtapas((e) => [...e, { status: s, quando: new Date().toISOString() }])
    } catch (e) {
      setErro((e as Error).message)
    }
  }

  async function perguntar() {
    if (!pergunta.trim()) return
    setPerguntando(true)
    try {
      const r = await api.perguntar(vaga.id, pergunta)
      setPreparo((p) => (p ? { ...p, respostas: [...p.respostas, r] } : p))
      setPergunta('')
    } catch (e) {
      setErro((e as Error).message)
    } finally {
      setPerguntando(false)
    }
  }

  const estudando = vaga.estudando ?? []
  const tem = vaga.obrigatorias.filter((t) => !vaga.faltando.includes(t) && !estudando.includes(t))
  const local =
    vaga.modelo === 'remoto'
      ? 'Remoto'
      : vaga.modelo === 'exterior'
        ? 'Remoto no exterior (vaga gringa, quase sempre em inglês)'
        : `${vaga.modelo === 'hibrido' ? 'Híbrido' : 'Presencial'} em ${vaga.cidade}`

  return (
    <article className="painel">
      <header className="painel-cabeca">
        <h2>{vaga.titulo}</h2>
        <p className="painel-meta">
          {vaga.empresa || 'Empresa não informada'}, {local}
          {vaga.publicadaEm && <>, publicada em {new Date(vaga.publicadaEm).toLocaleDateString('pt-BR')}</>}
        </p>
        <div className="painel-acoes">
          <button className="btn primario" onClick={preparar} disabled={preparando}>
            {preparando ? 'Preparando…' : preparo ? 'Preparar de novo' : 'Preparar candidatura'}
          </button>
          <a className="btn secundario" href={vaga.url.startsWith('http') ? vaga.url : undefined} target="_blank" rel="noreferrer" onClick={onAbriuSite}>
            Abrir vaga no site
          </a>
          {!emCandidatura(vaga.status) && (
            <button className="btn candidatei" onClick={() => mudarStatus('CANDIDATADO')}>
              ✓ Candidatei
            </button>
          )}
          <label className="status">
            Situação{' '}
            <select value={vaga.status} onChange={(e) => mudarStatus(e.target.value as Status)}>
              {STATUS.map((s) => (
                <option key={s} value={s}>
                  {rotuloStatus(s)}
                </option>
              ))}
            </select>
          </label>
        </div>
        {preparando && (
          <p className="nota">
            {iaDisponivel
              ? 'A IA está adaptando o currículo e as respostas. Leva uns 30 segundos.'
              : 'Montando o currículo sem IA (a chave não está configurada).'}
          </p>
        )}
        {erro && (
          <p className="erro" role="alert">
            {erro}
          </p>
        )}
      </header>

      {vaga.tambemEm.length > 0 && (
        <p className="tambem-em">
          Também apareceu em:{' '}
          {vaga.tambemEm.map((o, i) => (
            <span key={o.url}>
              {i > 0 && ', '}
              <a href={o.url} target="_blank" rel="noreferrer" onClick={onAbriuSite}>
                {o.fonte}
              </a>
            </span>
          ))}
        </p>
      )}

      {(emCandidatura(vaga.status) || etapas.some((e) => emCandidatura(e.status))) && (
        <section className="andamento">
          <h3>Andamento da candidatura</h3>
          {etapas.length === 0 ? (
            <p className="nota">
              Você marcou esta vaga antes de o Radar guardar datas. Daqui para frente, cada mudança de situação fica
              registrada aqui.
            </p>
          ) : (
            <ol className="linha-tempo">
              {etapas.map((e, i) => (
                <li key={i} className={`etapa etapa-${e.status.toLowerCase()}`}>
                  <strong>{rotuloStatus(e.status)}</strong> <span className="nota">{dataLonga(e.quando)}</span>
                </li>
              ))}
            </ol>
          )}
          {vaga.status === 'CANDIDATADO' && (
            <p className="nota">
              Quando a empresa responder, mude a situação acima para Teste técnico, Entrevista, Proposta ou Recusado.
            </p>
          )}
        </section>
      )}

      {cola && (
        <section className="cola">
          <h3>Cola para a entrevista</h3>
          {cola.citar.length > 0 && (
            <>
              <p className="nota">O que contar de você, com o que a vaga pede:</p>
              <ul>
                {cola.citar.map((c) => (
                  <li key={c.nome}>
                    <strong>{c.nome}</strong>
                    {c.tecnologias.length > 0 && <> ({c.tecnologias.join(', ')})</>}
                    {c.descricao && <>: {c.descricao}</>}
                  </li>
                ))}
              </ul>
            </>
          )}
          {cola.revisar.length > 0 && (
            <p>
              <strong>Revisar antes:</strong> {cola.revisar.join(', ')}. Se perguntarem, diga com sinceridade o que já
              estudou e como aprende.
            </p>
          )}
          <p className="nota">Perguntas para levar:</p>
          <ul>
            {cola.perguntas.map((p) => (
              <li key={p}>{p}</li>
            ))}
          </ul>
        </section>
      )}

      <section className="techs">
        <h3>O que a vaga pede</h3>
        <ul className="chips">
          {tem.map((t) => (
            <li key={t} className="chip tem">
              {t}
            </li>
          ))}
          {estudando.map((t) => (
            <li key={t} className="chip estudo" title="Você está estudando">
              {t} (estudando)
            </li>
          ))}
          {vaga.faltando.map((t) => (
            <li key={t} className="chip falta" title="Não está no seu perfil">
              {t}
            </li>
          ))}
          {vaga.obrigatorias.length === 0 && <li className="nota">Não achei tecnologias na descrição.</li>}
        </ul>
        {vaga.desejaveis.length > 0 && (
          <p className="desejaveis">Diferenciais: {vaga.desejaveis.join(', ')}</p>
        )}
      </section>

      {gupy.length > 0 && (
        <section className="gupy">
          <h3>Personalização na Gupy</h3>
          <p className="nota">Escolha estas {gupy.length === 3 ? '3' : gupy.length} habilidades do seu perfil:</p>
          <ol className="gupy-lista">
            {gupy.map((g) => (
              <li key={g.habilidade}>
                <strong>{g.habilidade}</strong> <span className="nota">{g.motivo}</span>
              </li>
            ))}
          </ol>
        </section>
      )}

      <section className="salario">
        <h3>Salário</h3>
        <p className="salario-faixa">
          {faixaEmReais(vaga.salario)}
          <span className="nota"> por mês, {vaga.salario.informado ? 'informado na vaga' : `estimativa para ${vaga.salario.nivel.toLowerCase()}`}{vaga.salario.pj ? ', PJ' : ''}</span>
        </p>
        <p>
          Pretensão sugerida: <strong>{emReais(vaga.salario.sugestao)}</strong>
        </p>
        <p className="nota">{vaga.salario.explicacao}</p>
      </section>

      {preparo && (
        <section className="preparo">
          <div className="preparo-cv">
            <h3>Currículo para esta vaga</h3>
            <div className="botoes-pdf">
              <a className="btn secundario" href={api.pdfUrl(vaga.id) + `?t=${Date.now()}`} target="_blank" rel="noreferrer">
                Abrir PDF
              </a>
              <button className="btn primario" onClick={salvarPdf}>
                Salvar na pasta de currículos
              </button>
            </div>
            {salvo && (
              <p className="salvo">
                Salvo em <code>{salvo}</code>{' '}
                <button className="link" onClick={abrirPasta}>
                  Abrir pasta
                </button>
              </p>
            )}
            <p className="nota">
              {preparo.usouIa ? 'Textos reescritos pela IA a partir do seu perfil.' : 'Montado sem IA, com o texto do seu perfil.'}{' '}
              Salvo em <code>{preparo.pasta}</code>
            </p>
          </div>
          {preparo.avisos.length > 0 && (
            <ul className="avisos">
              {preparo.avisos.map((a) => (
                <li key={a}>{a}</li>
              ))}
            </ul>
          )}
          <h3>Respostas</h3>
          <SeusLinks contato={contato} />
          {preparo.respostas.map((r, i) => (
            <CartaoResposta key={i} resposta={r} />
          ))}
          <div className="perguntar">
            <label htmlFor="pergunta">Apareceu outra pergunta? Cole aqui.</label>
            <textarea
              id="pergunta"
              rows={3}
              value={pergunta}
              onChange={(e) => setPergunta(e.target.value)}
              placeholder="Ex.: Conte sobre uma situação em que você resolveu um problema difícil."
            />
            <button className="btn secundario" onClick={perguntar} disabled={perguntando || !pergunta.trim()}>
              {perguntando ? 'Escrevendo…' : 'Escrever resposta'}
            </button>
          </div>
        </section>
      )}

      <SecaoEmail key={vaga.id} vagaId={vaga.id} temPdf={!!preparo} />

      <section className="descricao">
        <button className="link" onClick={() => setDescricaoAberta(!descricaoAberta)} aria-expanded={descricaoAberta}>
          {descricaoAberta ? 'Esconder descrição da vaga' : 'Ver descrição da vaga'}
        </button>
        {descricaoAberta && <pre className="descricao-texto">{vaga.descricao}</pre>}
      </section>
    </article>
  )
}

/** Para vagas que pedem o currículo por e-mail: o Radar monta o rascunho, você revisa, anexa e envia. */
function SecaoEmail({ vagaId, temPdf }: { vagaId: string; temPdf: boolean }) {
  const [email, setEmail] = useState<EmailCandidatura | null>(null)
  const [para, setPara] = useState('')
  const [assunto, setAssunto] = useState('')
  const [texto, setTexto] = useState('')
  const [carregando, setCarregando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const [copiado, setCopiado] = useState<string | null>(null)

  async function preparar() {
    setCarregando(true)
    setErro(null)
    try {
      const e = await api.email(vagaId)
      setEmail(e)
      setPara(e.destinatario ?? '')
      setAssunto(e.assunto)
      setTexto(e.texto)
    } catch (e) {
      setErro((e as Error).message)
    } finally {
      setCarregando(false)
    }
  }

  async function copiar(qual: string, valor: string) {
    await navigator.clipboard.writeText(valor)
    setCopiado(qual)
    setTimeout(() => setCopiado(null), 1500)
  }

  const mailto = `mailto:${encodeURIComponent(para.trim())}?subject=${encodeURIComponent(assunto)}&body=${encodeURIComponent(texto)}`

  return (
    <section className="secao-email">
      <h3>Candidatura por e-mail</h3>
      {!email ? (
        <>
          <p className="nota">A vaga pede o currículo por e-mail? O Radar escreve o assunto e o texto para você revisar.</p>
          <button className="btn secundario" onClick={preparar} disabled={carregando}>
            {carregando ? 'Preparando…' : 'Preparar e-mail'}
          </button>
          {erro && <p className="erro">{erro}</p>}
        </>
      ) : (
        <div className="email-rascunho">
          <label>
            <span className="resposta-pergunta">Para</span>
            <input
              type="email"
              value={para}
              onChange={(e) => setPara(e.target.value)}
              placeholder="A vaga não traz um e-mail. Cole aqui o endereço."
            />
          </label>
          <label>
            <span className="resposta-pergunta">Assunto</span>
            <span className="email-linha">
              <input value={assunto} onChange={(e) => setAssunto(e.target.value)} />
              <button className="btn mini" onClick={() => copiar('assunto', assunto)}>
                {copiado === 'assunto' ? 'Copiado' : 'Copiar'}
              </button>
            </span>
          </label>
          <label>
            <span className="resposta-pergunta">Texto</span>
            <textarea value={texto} onChange={(e) => setTexto(e.target.value)} rows={12} />
          </label>
          <div className="email-acoes">
            <button className="btn mini" onClick={() => copiar('texto', texto)}>
              {copiado === 'texto' ? 'Copiado' : 'Copiar texto'}
            </button>
            {para.trim() ? (
              <a className="btn primario" href={mailto}>
                Abrir no e-mail
              </a>
            ) : (
              <button className="btn primario" disabled title="Preencha o campo Para">
                Abrir no e-mail
              </button>
            )}
          </div>
          <p className="nota">
            Anexe o arquivo <code>{email.anexo}</code>
            {temPdf ? ' (use "Salvar na pasta de currículos" acima para achá-lo fácil).' : '. Prepare a candidatura antes para gerar o PDF.'}{' '}
            O Radar não envia nada: você revisa e clica em enviar no seu e-mail.
          </p>
        </div>
      )}
    </section>
  )
}

function CartaoResposta({ resposta }: { resposta: Resposta }) {
  const [texto, setTexto] = useState(resposta.texto)
  const [copiado, setCopiado] = useState(false)
  const pendente = texto.includes('[COMPLETAR')

  async function copiar() {
    await navigator.clipboard.writeText(texto)
    setCopiado(true)
    setTimeout(() => setCopiado(false), 1500)
  }

  return (
    <div className={`resposta ${pendente ? 'pendente' : ''}`}>
      <p className="resposta-pergunta">{resposta.pergunta}</p>
      <textarea value={texto} onChange={(e) => setTexto(e.target.value)} rows={Math.min(10, 2 + Math.ceil(texto.length / 70))} />
      <div className="resposta-rodape">
        {pendente && <span className="nota">Complete os trechos marcados antes de enviar.</span>}
        {resposta.avisos.map((a) => (
          <span key={a} className="aviso-curto">
            {a}
          </span>
        ))}
        <button className="btn mini" onClick={copiar}>
          {copiado ? 'Copiado' : 'Copiar'}
        </button>
      </div>
    </div>
  )
}

function SeusLinks({ contato }: { contato: Props['contato'] }) {
  const links = [
    { rotulo: 'Link do LinkedIn', url: contato?.linkedin },
    { rotulo: 'Link do GitHub', url: contato?.github },
  ].filter((l): l is { rotulo: string; url: string } => !!l.url)
  if (links.length === 0) return null
  return (
    <div className="seus-links">
      {links.map((l) => (
        <CampoCopiavel key={l.rotulo} rotulo={l.rotulo} valor={l.url} />
      ))}
    </div>
  )
}

function CampoCopiavel({ rotulo, valor }: { rotulo: string; valor: string }) {
  const [copiado, setCopiado] = useState(false)
  async function copiar() {
    await navigator.clipboard.writeText(valor)
    setCopiado(true)
    setTimeout(() => setCopiado(false), 1500)
  }
  return (
    <div className="campo-copiavel">
      <span className="resposta-pergunta">{rotulo}</span>
      <a href={valor} target="_blank" rel="noreferrer">
        {valor}
      </a>
      <button className="btn mini" onClick={copiar}>
        {copiado ? 'Copiado' : 'Copiar'}
      </button>
    </div>
  )
}
