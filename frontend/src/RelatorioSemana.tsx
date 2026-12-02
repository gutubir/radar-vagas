import { useEffect, useState } from 'react'
import { api, type Relatorio, type Trilha } from './api'

const NIVEL = { usa: 'você usa', basico: 'você sabe o básico', estudo: 'você está estudando' }

export function RelatorioSemana({ trilha = 'dev' }: { trilha?: Trilha }) {
  const [r, setR] = useState<Relatorio | null>(null)
  const [erro, setErro] = useState<string | null>(null)

  useEffect(() => {
    setR(null)
    api.relatorio(trilha).then(setR).catch((e) => setErro((e as Error).message))
  }, [trilha])

  if (erro) return <main className="relatorio"><p className="erro">{erro}</p></main>
  if (!r) return <main className="relatorio"><p className="nota">Carregando…</p></main>

  const semana = new Date(r.semana + 'T12:00:00').toLocaleDateString('pt-BR', { day: 'numeric', month: 'long' })
  const ranking = r.ranking.slice(0, 15)
  const max = Math.max(1, ...ranking.map((c) => c.vagas))
  const maxSemana = Math.max(1, ...r.evolucao.map((s) => s.total))

  return (
    <main className="relatorio">
      <h1>Semana de {semana}</h1>
      <p className="relatorio-sub">
        {r.totalVagas === 0
          ? 'Ainda não há vagas coletadas nesta semana.'
          : `${r.totalVagas} vagas júnior coletadas: ${r.porFaixa.COMBINA ?? 0} combinam, ${r.porFaixa.PARCIAL ?? 0} quase lá, ${r.porFaixa.FORA ?? 0} fora do perfil.`}
      </p>

      {r.topFaltando.length > 0 && (
        <section className="aprender">
          <h2>O que aprender agora</h2>
          <p className="nota">As tecnologias que mais apareceram e que você ainda não tem no perfil.</p>
          <ol>
            {r.topFaltando.map((c) => (
              <li key={c.tecnologia}>
                <h3>{c.tecnologia}</h3>
                <p className="numeros">
                  Em {c.vagas} {c.vagas === 1 ? 'vaga' : 'vagas'} da semana
                  {c.liberaria > 0 && `; aparece entre o que falta em ${c.liberaria}`}
                </p>
                <p>{r.sugestoesProjeto[c.tecnologia]}</p>
              </li>
            ))}
          </ol>
          <p className="nota">
            Quando terminar o projeto, coloque a tecnologia no seu <code>perfil.yaml</code> (como <code>estudo</code> ou{' '}
            <code>basico</code>) e as vagas são reclassificadas.
          </p>
        </section>
      )}

      {ranking.length > 0 && (
        <section className="ranking">
          <h2>O que as vagas pediram</h2>
          <ul>
            {ranking.map((c) => (
              <li key={c.tecnologia} className={c.nivel ? 'tem' : 'falta'}>
                <span className="r-nome">{c.tecnologia}</span>
                <span className="r-barra" aria-hidden="true">
                  <span style={{ width: `${(c.vagas / max) * 100}%` }} />
                </span>
                <span className="r-num">{c.vagas}</span>
                <span className="r-nivel">{c.nivel ? NIVEL[c.nivel] : 'não está no perfil'}</span>
              </li>
            ))}
          </ul>
        </section>
      )}

      <section className="evolucao">
        <h2>Últimas 8 semanas</h2>
        <div className="colunas" role="img" aria-label="Vagas por semana, divididas por faixa">
          {r.evolucao.map((s) => (
            <div key={s.semana} className="semana">
              <div className="pilha" style={{ height: `${(s.total / maxSemana) * 100}%` }} title={`${s.total} vagas`}>
                {s.total > 0 && (
                  <>
                    <span className="p-fora" style={{ flexGrow: s.fora }} />
                    <span className="p-parcial" style={{ flexGrow: s.parcial }} />
                    <span className="p-combina" style={{ flexGrow: s.combina }} />
                  </>
                )}
              </div>
              <span className="semana-rotulo">
                {new Date(s.semana + 'T12:00:00').toLocaleDateString('pt-BR', { day: '2-digit', month: '2-digit' })}
              </span>
            </div>
          ))}
        </div>
        <p className="legenda">
          <span className="l-combina">Combinam</span> <span className="l-parcial">Quase lá</span>{' '}
          <span className="l-fora">Fora</span>
        </p>
      </section>
    </main>
  )
}
