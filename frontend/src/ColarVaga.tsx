import { useEffect, useRef, useState } from 'react'
import { api, type Vaga } from './api'

interface Props {
  onFechar: () => void
  onImportada: (v: Vaga) => void
}

export function ColarVaga({ onFechar, onImportada }: Props) {
  const [url, setUrl] = useState('')
  const [texto, setTexto] = useState('')
  const [enviando, setEnviando] = useState(false)
  const [erro, setErro] = useState<string | null>(null)
  const dialogo = useRef<HTMLDialogElement>(null)

  useEffect(() => {
    dialogo.current?.showModal()
  }, [])

  async function importar(e: React.FormEvent) {
    e.preventDefault()
    setEnviando(true)
    setErro(null)
    try {
      onImportada(await api.importar(url.trim(), texto.trim()))
    } catch (err) {
      setErro((err as Error).message)
    } finally {
      setEnviando(false)
    }
  }

  return (
    <dialog ref={dialogo} className="dialogo" onClose={onFechar}>
      <form onSubmit={importar}>
        <h2>Colar uma vaga</h2>
        <p className="nota">
          Do LinkedIn ou do Indeed: abra a vaga, selecione o texto todo (Ctrl+A), copie e cole abaixo junto com o link.
          A primeira linha do texto vira o título.
        </p>
        <label>
          Link da vaga
          <input type="url" value={url} onChange={(e) => setUrl(e.target.value)} placeholder="https://www.linkedin.com/jobs/view/…" />
        </label>
        <label>
          Texto da vaga
          <textarea rows={10} value={texto} onChange={(e) => setTexto(e.target.value)} />
        </label>
        {erro && (
          <p className="erro" role="alert">
            {erro}
          </p>
        )}
        <div className="dialogo-acoes">
          <button type="button" className="btn secundario" onClick={() => dialogo.current?.close()}>
            Cancelar
          </button>
          <button type="submit" className="btn primario" disabled={enviando || (!url.trim() && !texto.trim())}>
            {enviando ? 'Adicionando…' : 'Adicionar vaga'}
          </button>
        </div>
      </form>
    </dialog>
  )
}
