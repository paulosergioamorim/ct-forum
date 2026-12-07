import { useQueryClient } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { useCreatePost } from '../api/generated/hooks/useCreatePost'
import { useGetMe } from '../api/generated/hooks/useGetMe'
import { useListCategories } from '../api/generated/hooks/useListCategories'
import type { PostResponse } from '../api/generated/types/PostResponse'
import { uploadAttachment } from '../api/uploadAttachment'
import { ConfirmDialog } from '../components/ConfirmDialog'
import { CloseIcon, PlusIcon } from '../components/icons'
import { QueryState } from '../components/QueryState'
import { ThemeToggle } from '../components/ThemeToggle'
import { Button, buttonVariants } from '../components/ui/button'
import { cn } from '../lib/cn'
import {
  BODY_MAX,
  canUse,
  type Errors,
  isDirty,
  postRefusal,
  TITLE_MAX,
  toRequest,
  validatePost,
} from '../lib/newPostForm'
import {
  ACCEPTED_TYPES,
  admit,
  badgeOf,
  contentTypeOf,
  formatFileSize,
  LOCATION_NOTICE,
  MAX_FILES,
  ONE_VIDEO_MESSAGE,
  type RowState,
  uploadFailure,
} from '../lib/uploadQueue'

const POSTS = [{ url: '/api/v1/posts' }]
const CATEGORY_POSTS = [{ url: '/api/v1/categories/:categoryId/posts' }]

const fieldClass =
  'border-2 border-foreground bg-card px-3.5 text-foreground shadow-1 placeholder:text-muted-foreground'
const alertClass =
  'border border-border bg-forbidden px-2.5 py-1.5 font-mono text-[13px] font-bold text-foreground'

type FileRow = {
  key: number
  name: string
  size: number
  type: string
  state: RowState
  pct: number
  id?: string
  error?: string
  abort: AbortController
}

const badgeTone: Record<RowState, string> = {
  ready: 'bg-cat-5',
  uploading: 'bg-highlight',
  error: 'bg-forbidden',
}

/** The Create post screen: the form, and after a 201 the "Publicado" card. */
export function NewPostPage() {
  const [round, setRound] = useState(0)
  const [published, setPublished] = useState<{ post: PostResponse; category: string; files: number } | null>(
    null,
  )
  return (
    <>
      <title>Criar post · Fórum</title>
      {published ? (
        <Published
          {...published}
          onAgain={() => {
            setPublished(null)
            setRound(round + 1)
          }}
        />
      ) : (
        <Form key={round} onPublished={(post, category, files) => setPublished({ post, category, files })} />
      )}
    </>
  )
}

function Header({ onClose }: { onClose: () => void }) {
  return (
    <div className="sticky top-0 z-10 -mx-4 -mt-4 flex items-center gap-2.5 border-b border-border bg-card px-4 py-3 lg:static lg:m-0 lg:border-0 lg:bg-transparent lg:p-0">
      <Button size="icon" aria-label="Fechar e voltar ao feed" onClick={onClose}>
        <CloseIcon />
      </Button>
      <h1 className="flex-1 text-[22px] font-semibold tracking-tight">Novo post</h1>
      <div className="lg:hidden">
        <ThemeToggle />
      </div>
    </div>
  )
}

function Form({
  onPublished,
}: {
  onPublished: (post: PostResponse, category: string, files: number) => void
}) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const categories = useListCategories()
  const me = useGetMe().data
  const [categoryId, setCategoryId] = useState<string | null>(null)
  const [title, setTitle] = useState('')
  const [body, setBody] = useState('')
  const [tried, setTried] = useState(false)
  const [message, setMessage] = useState<string | null>(null)
  const [asking, setAsking] = useState(false)
  const [files, setFiles] = useState<FileRow[]>([])
  const [videoMessage, setVideoMessage] = useState(false)
  const picker = useRef<HTMLInputElement>(null)
  const nextKey = useRef(0)
  const create = useCreatePost()

  const patch = (key: number, change: Partial<FileRow>) =>
    setFiles((rows) => rows.map((row) => (row.key === key ? { ...row, ...change } : row)))

  function addFiles(picked: File[]) {
    const { accepted, videoRefused } = admit(files, picked)
    setVideoMessage(videoRefused)
    const rows = accepted.map((file) => ({
      file,
      row: {
        key: nextKey.current++,
        name: file.name,
        size: file.size,
        type: file.type,
        state: 'uploading' as RowState,
        pct: 0,
        abort: new AbortController(),
      },
    }))
    setFiles((current) => [...current, ...rows.map(({ row }) => row)])
    for (const { file, row } of rows) {
      uploadAttachment(
        { name: file.name, contentType: contentTypeOf(file), blob: file },
        (pct) => patch(row.key, { pct }),
        row.abort.signal,
      ).then(
        (id) => patch(row.key, { state: 'ready', pct: 100, id }),
        (error) => {
          if (!row.abort.signal.aborted) patch(row.key, { state: 'error', error: uploadFailure(error) })
        },
      )
    }
  }

  function removeFile(row: FileRow) {
    row.abort.abort()
    setFiles((rows) => rows.filter((other) => other.key !== row.key))
    setVideoMessage(false)
  }

  const uploading = files.some((row) => row.state === 'uploading')
  const ready = files.filter((row) => row.state === 'ready')
  const full = files.length >= MAX_FILES

  const draft = { categoryId, title, body }
  const errors: Errors = tried ? validatePost(draft) : {}
  const leave = () => void navigate('/')
  const close = () => (isDirty(draft, files.length) ? setAsking(true) : leave())

  function publish() {
    setTried(true)
    setMessage(null)
    if (create.isPending || uploading || Object.keys(validatePost(draft)).length > 0 || !categoryId) return
    const chosen = categories.data?.find((c) => c.id === categoryId)
    create.mutate(
      {
        path: { categoryId },
        body: toRequest(
          { categoryId, title, body },
          ready.flatMap((row) => (row.id ? [row.id] : [])),
        ),
      },
      {
        onSuccess: (post) => {
          void queryClient.invalidateQueries({ queryKey: POSTS })
          void queryClient.invalidateQueries({ queryKey: CATEGORY_POSTS })
          onPublished(post, chosen?.name ?? '', ready.length)
        },
        onError: (error) => setMessage(postRefusal(error)),
      },
    )
  }

  return (
    <form
      noValidate
      className="flex flex-1 flex-col gap-5"
      onSubmit={(event) => {
        event.preventDefault()
        publish()
      }}
    >
      <Header onClose={close} />

      <fieldset className="flex flex-col gap-2.5 border-0 p-0">
        <legend className="mb-2.5 p-0 text-[13px] font-semibold">1. Categoria</legend>
        <QueryState query={categories}>
          {(list) => (
            <div className="flex flex-wrap gap-2.5">
              {list.map((category) => {
                const on = category.id === categoryId
                return (
                  <button
                    key={category.id}
                    type="button"
                    aria-pressed={on}
                    disabled={!me || !canUse(category, me)}
                    onClick={() => setCategoryId(category.id)}
                    className={cn(
                      'min-h-11 cursor-pointer border-2 border-foreground px-3.5 text-[13px] font-semibold disabled:cursor-not-allowed disabled:opacity-40',
                      on ? 'bg-primary text-primary-foreground' : 'bg-card text-foreground shadow-1',
                    )}
                  >
                    {category.name}
                  </button>
                )
              })}
            </div>
          )}
        </QueryState>
        {errors.category && (
          <p role="alert" className={alertClass}>
            {errors.category}
          </p>
        )}
      </fieldset>

      <div className="flex flex-col gap-2">
        <div className="flex items-baseline justify-between">
          <label htmlFor="titulo" className="text-[13px] font-semibold">
            2. Título
          </label>
          <span className="font-mono text-xs text-muted-foreground">
            {title.length}/{TITLE_MAX}
          </span>
        </div>
        <input
          id="titulo"
          type="text"
          value={title}
          onChange={(event) => setTitle(event.target.value)}
          placeholder="Resuma em uma frase"
          className={cn(fieldClass, 'h-13 text-lg font-semibold')}
        />
        {errors.title && (
          <p role="alert" className={alertClass}>
            {errors.title}
          </p>
        )}
      </div>

      <div className="flex flex-col gap-2">
        <div className="flex items-baseline justify-between">
          <label htmlFor="texto" className="text-[13px] font-semibold">
            3. Texto <span className="font-normal">(opcional)</span>
          </label>
          <span className="font-mono text-xs text-muted-foreground">
            {body.length}/{BODY_MAX}
          </span>
        </div>
        <textarea
          id="texto"
          rows={6}
          value={body}
          onChange={(event) => setBody(event.target.value)}
          placeholder="Escreva em Markdown…"
          className={cn(fieldClass, 'resize-none py-3 text-base leading-snug font-medium')}
        />
        {errors.body && (
          <p role="alert" className={alertClass}>
            {errors.body}
          </p>
        )}
        <p className="font-mono text-xs leading-snug text-muted-foreground">
          Markdown: **negrito**, listas, tabelas e código. Sem HTML, sem imagens no texto (use anexos) e links
          só com http, https ou mailto.
        </p>
      </div>

      <div className="flex flex-col gap-2.5">
        <div className="flex items-baseline justify-between">
          <span className="font-mono text-[13px] font-bold">
            4. Anexos <span className="font-normal">(opcional)</span>
          </span>
          <span className="font-mono text-xs text-muted-foreground">
            {files.length}/{MAX_FILES} · 1 vídeo no máximo
          </span>
        </div>
        {files.map((row) => (
          <div key={row.key} className="flex flex-col border border-border bg-card">
            <div className="flex items-center gap-2.5 py-2 pr-2 pl-3">
              <div className="min-w-0 flex-1 leading-tight">
                <div className="truncate font-mono text-sm font-bold">{row.name}</div>
                <div className="font-mono text-xs text-muted-foreground">{formatFileSize(row.size)}</div>
              </div>
              <span
                className={cn(
                  'border border-foreground px-2 py-0.5 font-mono text-xs font-bold tracking-wide text-cat-foreground uppercase',
                  badgeTone[row.state],
                )}
              >
                {badgeOf(row)}
              </span>
              <Button size="icon" aria-label={`Remover ${row.name}`} onClick={() => removeFile(row)}>
                <CloseIcon />
              </Button>
            </div>
            {row.state === 'uploading' && (
              <div
                role="progressbar"
                aria-label={`Envio de ${row.name}`}
                aria-valuenow={row.pct}
                aria-valuemin={0}
                aria-valuemax={100}
                className="h-3 border-t border-border bg-background"
              >
                <div className="h-full bg-primary" style={{ width: `${row.pct}%` }} />
              </div>
            )}
            {row.state === 'error' && (
              <p
                role="alert"
                className="border-t border-border bg-forbidden px-3 py-2 font-mono text-xs font-bold text-cat-foreground"
              >
                {row.error}
              </p>
            )}
          </div>
        ))}
        <input
          ref={picker}
          type="file"
          multiple
          hidden
          accept={ACCEPTED_TYPES.join(',')}
          aria-label="Arquivos"
          onChange={(event) => {
            addFiles([...(event.target.files ?? [])])
            event.target.value = ''
          }}
        />
        <Button
          className="h-12 border-dashed bg-transparent shadow-none"
          disabled={full}
          onClick={() => picker.current?.click()}
        >
          {!full && <PlusIcon />}
          {full ? 'Limite de 5 anexos atingido' : 'Adicionar arquivo'}
        </Button>
        {videoMessage && (
          <p role="alert" className="font-mono text-xs font-bold text-destructive">
            {ONE_VIDEO_MESSAGE}
          </p>
        )}
        <p className="font-mono text-xs leading-snug text-muted-foreground">{LOCATION_NOTICE}</p>
      </div>

      <div className="sticky bottom-0 z-10 -mx-4 -mb-4 mt-auto flex flex-col gap-2 border-t border-border bg-card px-4 pt-3 pb-3.5 lg:-mx-6 lg:-mb-6">
        {message && (
          <p
            role="alert"
            className="border border-border bg-highlight px-3 py-2 font-mono text-[13px] font-bold text-highlight-foreground"
          >
            {message}
          </p>
        )}
        <div className="flex items-center gap-2.5">
          <Button className="h-13 px-4" onClick={close}>
            Cancelar
          </Button>
          <Button
            type="submit"
            variant="primary"
            className="h-13 flex-1"
            disabled={create.isPending || uploading}
          >
            Publicar
          </Button>
        </div>
      </div>

      {asking && (
        <ConfirmDialog
          title="Descartar este post?"
          cancelLabel="Voltar"
          confirmLabel="Descartar"
          onCancel={() => setAsking(false)}
          onConfirm={leave}
        />
      )}
    </form>
  )
}

function Published({
  post,
  category,
  files,
  onAgain,
}: {
  post: PostResponse
  category: string
  files: number
  onAgain: () => void
}) {
  const navigate = useNavigate()
  return (
    <div className="flex flex-1 flex-col gap-5">
      <Header onClose={() => void navigate('/')} />
      <div role="status" className="flex flex-col border border-border bg-card shadow-2">
        <div className="border-b border-border bg-cat-5 px-3.5 py-3 font-mono text-sm font-bold text-cat-foreground">
          Publicado
        </div>
        <div className="flex flex-col gap-3 px-3.5 py-4">
          <h2 className="text-[26px] leading-tight font-semibold tracking-tight">{post.title}</h2>
          <p className="font-mono text-[13px] text-muted-foreground">
            em {category} · {files} anexo(s)
          </p>
          <Link
            to={`/posts/${post.id}`}
            className={cn(buttonVariants({ variant: 'primary' }), 'h-12 no-underline')}
          >
            Ver o post
          </Link>
          <Button className="h-12" onClick={onAgain}>
            Escrever outro
          </Button>
        </div>
      </div>
    </div>
  )
}
