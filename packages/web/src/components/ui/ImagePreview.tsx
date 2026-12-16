import { AnimatePresence } from 'motion/react'
import { useRef, useState } from 'react'
import { Button } from './button'
import { CloseIcon, PaperclipIcon } from './icons'
import { Modal } from './Modal'
import { boxClass } from './styles'

type Props = {
  fileName: string
  /** The size as the reader reads it ("106 KB"). */
  sizeLabel: string
  url: string
  /** What the author says the image shows; without it the picture is decorative. */
  altText: string | null
}

/** An image attachment: a thumbnail that enlarges in a dialog, with the link to the file under it. */
export function ImagePreview({ fileName, sizeLabel, url, altText }: Props) {
  const [enlarged, setEnlarged] = useState(false)
  const [failed, setFailed] = useState(false)
  const opener = useRef<HTMLButtonElement>(null)
  const name = altText ?? fileName

  return (
    <figure className={`${boxClass} flex h-full w-fit max-w-full flex-col overflow-hidden`}>
      {failed ? (
        <p className="px-4 py-6 text-center text-sm text-muted-foreground">
          Não foi possível carregar a imagem
        </p>
      ) : (
        <button
          ref={opener}
          type="button"
          aria-haspopup="dialog"
          aria-label={`Ampliar imagem: ${name}`}
          onClick={() => setEnlarged(true)}
          className="flex h-48 w-full cursor-pointer items-center justify-center bg-muted"
        >
          <img
            src={url}
            alt={altText ?? ''}
            loading="lazy"
            decoding="async"
            onError={() => setFailed(true)}
            className="block max-h-full w-auto max-w-64 object-contain"
          />
        </button>
      )}
      <figcaption className="flex flex-1 flex-wrap items-center gap-x-2 border-t border-border px-3 py-2 text-sm">
        <a
          href={url}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-flex min-h-11 max-w-full items-center gap-2 font-medium wrap-anywhere text-accent underline-offset-2 hover:underline dense:min-h-8"
        >
          <PaperclipIcon />
          {fileName} <span className="font-normal text-muted-foreground">({sizeLabel})</span>
        </a>
        {!altText && <span className="text-muted-foreground">sem descrição</span>}
      </figcaption>
      <AnimatePresence onExitComplete={() => opener.current?.focus()}>
        {enlarged && (
          <Modal
            label={`Imagem: ${name}`}
            onClose={() => setEnlarged(false)}
            className="m-auto w-[calc(100%-2rem)] max-w-4xl rounded-lg"
          >
            <div className="flex flex-col gap-3 p-4">
              <div className="flex justify-end">
                <Button size="icon" variant="ghost" aria-label="Fechar" onClick={() => setEnlarged(false)}>
                  <CloseIcon />
                </Button>
              </div>
              <img src={url} alt={altText ?? ''} className="max-h-[70dvh] w-full object-contain" />
              <p className="text-sm wrap-anywhere">{altText ?? 'Imagem sem descrição'}</p>
            </div>
          </Modal>
        )}
      </AnimatePresence>
    </figure>
  )
}
