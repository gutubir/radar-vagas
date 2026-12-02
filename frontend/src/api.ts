export type Faixa = 'COMBINA' | 'PARCIAL' | 'FORA'
export type Status =
  | 'NOVA'
  | 'PREPARADA'
  | 'CANDIDATADO'
  | 'TESTE'
  | 'ENTREVISTA'
  | 'PROPOSTA'
  | 'RECUSADO'
  | 'DESCARTADA'
  | 'ENCERRADA'

/** Já mandou o currículo: a vaga sai das listas de busca e vai para "Já me candidatei". */
export const CANDIDATURA: Status[] = ['CANDIDATADO', 'TESTE', 'ENTREVISTA', 'PROPOSTA', 'RECUSADO']
export const emCandidatura = (s: Status) => CANDIDATURA.includes(s)

export interface OutroSite {
  fonte: string
  url: string
}

export interface Etapa {
  status: Status
  quando: string
}

export interface Vaga {
  id: string
  fonte: string
  titulo: string
  empresa: string
  cidade: string
  uf: string
  modelo: 'remoto' | 'hibrido' | 'presencial' | 'exterior'
  url: string
  descricao: string
  publicadaEm: string | null
  coletadaEm: string
  obrigatorias: string[]
  desejaveis: string[]
  faixa: Faixa | null
  faltando: string[]
  status: Status
  salario: Salario
  /** A mesma vaga apareceu também nestes sites. */
  tambemEm: OutroSite[]
  /** Quando entrou na etapa atual (null se mudou antes de o Radar guardar datas). */
  etapaDesde: string | null
  /** Das obrigatórias, as que você marcou como "estudo" no perfil. */
  estudando: string[]
  /** Desenvolvimento (inclui QA e dados) ou DevOps/infraestrutura: a tela mostra uma trilha por vez. */
  trilha: Trilha
}

export type Trilha = 'dev' | 'devops'

/** Cola para a entrevista, montada com o perfil e a vaga. */
export interface ResumoEntrevista {
  pede: { nome: string; nivel: string }[]
  diferenciais: string[]
  citar: { nome: string; tecnologias: string[]; descricao: string }[]
  revisar: string[]
  perguntas: string[]
}

/** "Falta: Kubernetes", "Falta (estudando): C#" ou as duas juntas; vazio quando não falta nada. */
export function textoFalta(v: Pick<Vaga, 'faltando' | 'estudando'>) {
  const partes: string[] = []
  if (v.faltando.length > 0) partes.push(`Falta: ${v.faltando.join(', ')}`)
  const estudando = v.estudando ?? []
  if (estudando.length > 0) partes.push(`${partes.length ? 'estudando' : 'Falta (estudando)'}: ${estudando.join(', ')}`)
  return partes.join(' · ')
}

/** Descartada por você ou encerrada pela empresa: some das listas, a não ser que peça para ver. */
export const foraDaBusca = (s: Status) => s === 'DESCARTADA' || s === 'ENCERRADA'

/** Mensal, em R$. informado = a própria vaga diz; senão, estimativa de mercado pelo nível. */
export interface Salario {
  min: number
  max: number
  informado: boolean
  nivel: string
  pj: boolean
  sugestao: number
  explicacao: string
}

export interface EscolhaGupy {
  habilidade: string
  motivo: string
}

export interface Resposta {
  pergunta: string
  texto: string
  avisos: string[]
}

export interface Preparo {
  vagaId: string
  pasta: string
  pdf: string
  respostas: Resposta[]
  avisos: string[]
  usouIa: boolean
}

/** Rascunho do e-mail de candidatura. destinatario é null quando a vaga não traz um e-mail. */
export interface EmailCandidatura {
  destinatario: string | null
  assunto: string
  texto: string
  anexo: string
}

export interface ResultadoColeta {
  quando: string
  novas: number
  combinam: number
  encontradasPorFonte: Record<string, number>
  erros: Record<string, string>
}

export interface ContagemTech {
  tecnologia: string
  vagas: number
  nivel: 'usa' | 'basico' | 'estudo' | null
  liberaria: number
}

export interface Relatorio {
  semana: string
  totalVagas: number
  porFaixa: Record<string, number>
  ranking: ContagemTech[]
  topFaltando: ContagemTech[]
  sugestoesProjeto: Record<string, string>
  evolucao: { semana: string; total: number; combina: number; parcial: number; fora: number }[]
}

export interface LinkBusca {
  site: string
  rotulo: string
  url: string
  trilha: Trilha
}

export interface PerfilInfo {
  arquivo: string
  iaDisponivel: boolean
  googleConfigurado: boolean
  perfil: {
    contato: { nome: string; github: string | null; linkedin: string | null } | null
    habilidades: Record<string, string>
  }
}

async function pedir<T>(url: string, init?: RequestInit): Promise<T> {
  const r = await fetch(url, {
    ...init,
    headers: init?.body ? { 'Content-Type': 'application/json' } : undefined,
  })
  if (!r.ok) {
    let msg = `Erro ${r.status}`
    try {
      const corpo = await r.json()
      if (corpo?.erro) msg = corpo.erro
    } catch {
      /* sem corpo */
    }
    throw new Error(msg)
  }
  if (r.status === 204) return undefined as T
  return r.json()
}

export const api = {
  vagas: () => pedir<Vaga[]>('/api/vagas'),
  detalhe: (id: string) =>
    pedir<{ vaga: Vaga; preparo: Preparo | null; gupy: EscolhaGupy[]; etapas: Etapa[] }>(`/api/vagas/${id}`),
  salvarPdf: (id: string) => pedir<{ arquivo: string; pasta: string }>(`/api/vagas/${id}/salvar-pdf`, { method: 'POST' }),
  email: (id: string) => pedir<EmailCandidatura>(`/api/vagas/${id}/email`),
  abrirPasta: (id: string) => pedir<void>(`/api/vagas/${id}/abrir-pasta`, { method: 'POST' }),
  versao: () => pedir<{ versao: string; coletando: boolean }>('/api/versao'),
  coletar: () => pedir<ResultadoColeta>('/api/coletar', { method: 'POST' }),
  ultimaColeta: () => pedir<ResultadoColeta | undefined>('/api/coletar/ultima'),
  importar: (url: string, texto: string) =>
    pedir<Vaga>('/api/vagas/importar', { method: 'POST', body: JSON.stringify({ url, texto }) }),
  preparar: (id: string) => pedir<Preparo>(`/api/vagas/${id}/preparar`, { method: 'POST' }),
  perguntar: (id: string, pergunta: string) =>
    pedir<Resposta>(`/api/vagas/${id}/perguntar`, { method: 'POST', body: JSON.stringify({ pergunta }) }),
  entrevista: (id: string) => pedir<ResumoEntrevista>(`/api/vagas/${id}/entrevista`),
  status: (id: string, status: Status) =>
    pedir<Vaga>(`/api/vagas/${id}`, { method: 'PATCH', body: JSON.stringify({ status }) }),
  relatorio: (trilha: Trilha = 'dev') => pedir<Relatorio>(`/api/relatorio?trilha=${trilha}`),
  links: () => pedir<LinkBusca[]>('/api/links-busca'),
  perfil: () => pedir<PerfilInfo>('/api/perfil'),
  reclassificar: () => pedir<{ vagas: number }>('/api/perfil/reclassificar', { method: 'POST' }),
  pdfUrl: (id: string) => `/api/vagas/${id}/curriculo.pdf`,
}

const reais = new Intl.NumberFormat('pt-BR', { style: 'currency', currency: 'BRL', maximumFractionDigits: 0 })
export const emReais = (n: number) => reais.format(n)
export const faixaEmReais = (s: Salario) => (s.min === s.max ? emReais(s.min) : `${emReais(s.min)} a ${emReais(s.max)}`)
