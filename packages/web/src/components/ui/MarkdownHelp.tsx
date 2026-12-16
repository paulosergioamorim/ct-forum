import { AnimatePresence } from 'motion/react'
import { useRef, useState } from 'react'
import { Button } from './button'
import { CloseIcon, HelpIcon } from './icons'
import { Markdown } from './Markdown'
import { Modal } from './Modal'

const EXAMPLES = [
  { title: 'Ênfase', source: '**negrito**, *itálico* e ~~tachado~~' },
  { title: 'Títulos', source: '## Um título\n### Um subtítulo' },
  { title: 'Listas', source: '- um item\n- outro item\n\n1. primeiro\n2. segundo' },
  { title: 'Citação', source: '> o que alguém disse' },
  {
    title: 'Código',
    source: 'Use `código` no meio do texto, ou um bloco:\n\n```\nfor (i in 1..3) println(i)\n```',
  },
  { title: 'Link', source: '[texto do link](https://exemplo.com)' },
  { title: 'Tabela', source: '| Nome | Nota |\n| --- | --- |\n| Ana | 9 |\n| Bia | 8 |' },
  { title: 'Menção', source: '@apelido avisa a pessoa de que você a citou' },
]

/** A "?" that opens a dialog showing each Markdown form the forum reads, as written and as it will look. */
export function MarkdownHelp() {
  const [open, setOpen] = useState(false)
  const opener = useRef<HTMLButtonElement>(null)

  return (
    <>
      <Button
        ref={opener}
        type="button"
        size="icon"
        variant="ghost"
        aria-label="Como usar Markdown"
        aria-haspopup="dialog"
        className="-my-3 -ml-1"
        onClick={() => setOpen(true)}
      >
        <HelpIcon />
      </Button>
      <AnimatePresence onExitComplete={() => opener.current?.focus()}>
        {open && (
          <Modal
            label="Como usar Markdown"
            onClose={() => setOpen(false)}
            className="m-auto w-[calc(100%-2rem)] max-w-2xl rounded-lg"
          >
            <div className="flex flex-col gap-4 p-4">
              <div className="flex items-center justify-between gap-2">
                <h2 className="text-base font-semibold">Como usar Markdown</h2>
                <Button size="icon" variant="ghost" aria-label="Fechar" onClick={() => setOpen(false)}>
                  <CloseIcon />
                </Button>
              </div>
              <p className="text-sm text-muted-foreground">
                Markdown é um jeito de formatar o texto escrevendo símbolos. À esquerda está o que você
                escreve; à direita, como aparece no post.
              </p>
              <ul className="flex flex-col gap-3">
                {EXAMPLES.map(({ title, source }) => (
                  <li key={title} className="flex flex-col gap-2 rounded-md border border-border p-3">
                    <h3 className="text-sm font-semibold">{title}</h3>
                    <div className="grid gap-3 text-sm md:grid-cols-2">
                      <pre className="overflow-x-auto rounded-md bg-muted p-3 font-mono text-[13px] whitespace-pre-wrap">
                        {source}
                      </pre>
                      <Markdown>{source}</Markdown>
                    </div>
                  </li>
                ))}
              </ul>
              <p className="text-[13px] text-muted-foreground">
                Não vale HTML nem imagens no texto (anexe a imagem ao post), e links só com http, https ou
                mailto.
              </p>
            </div>
          </Modal>
        )}
      </AnimatePresence>
    </>
  )
}
