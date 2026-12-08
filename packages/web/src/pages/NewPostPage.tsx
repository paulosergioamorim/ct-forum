import { useQueryClient } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { type Control, useForm, useWatch } from 'react-hook-form'
import { useNavigate } from 'react-router'
import { useCreatePost } from '@/api/generated/hooks/useCreatePost'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { CloseIcon, PlusIcon } from '@/components/ui/icons'
import { QueryState } from '@/components/ui/QueryState'
import {
  ACCEPTED_TYPES,
  admit,
  BODY_MAX,
  badgeOf,
  canUse,
  contentTypeOf,
  formatFileSize,
  isDirty,
  LOCATION_NOTICE,
  MAX_FILES,
  type NewPostValues,
  newPostResolver,
  ONE_VIDEO_MESSAGE,
  postRefusal,
  type RowState,
  TITLE_MAX,
  toRequest,
  uploadAttachment,
  uploadFailure,
} from '@/features/new-post'
import { ThemeToggle } from '@/features/theme'
import { cn } from '@/lib/cn'
import { notify } from '@/lib/notify'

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

/** The Create post screen: the form; a 201 goes to the post with the toast "Publicado" (AD-082). */
export function NewPostPage() {
  return (
    <>
      <title>Criar post · Fórum</title>
      <Form />
    </>
  )
}

/** "n/max" of a field: the only part of the form that renders on each keystroke. */
function Counter({
  control,
  name,
  max,
}: {
  control: Control<NewPostValues>
  name: 'title' | 'body'
  max: number
}) {
  const value = useWatch({ control, name })
  return (
    <span className="font-mono text-xs text-muted-foreground">
      {(value ?? '').length}/{max}
    </span>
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

function Form() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const categories = useListCategories()
  const me = useGetMe().data
  const { register, handleSubmit, setValue, getValues, control, formState } = useForm<NewPostValues>({
    resolver: newPostResolver,
    defaultValues: { categoryId: '', title: '', body: '' },
  })
  const { errors } = formState
  const categoryId = useWatch({ control, name: 'categoryId' })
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

  const leave = () => void navigate('/')
  const close = () => (isDirty(getValues(), files.length) ? setAsking(true) : leave())

  function publish(values: NewPostValues) {
    if (create.isPending || uploading) return
    create.mutate(
      {
        path: { categoryId: values.categoryId },
        body: toRequest(
          values,
          ready.flatMap((row) => (row.id ? [row.id] : [])),
        ),
      },
      {
        onSuccess: (post) => {
          void queryClient.invalidateQueries({ queryKey: POSTS })
          void queryClient.invalidateQueries({ queryKey: CATEGORY_POSTS })
          notify.success('Publicado')
          void navigate(`/posts/${post.id}`)
        },
        onError: (error) => notify.error(postRefusal(error)),
      },
    )
  }

  return (
    <form noValidate className="flex flex-1 flex-col gap-5" onSubmit={handleSubmit(publish)}>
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
                    onClick={() =>
                      setValue('categoryId', category.id, { shouldValidate: formState.isSubmitted })
                    }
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
        {errors.categoryId && (
          <p role="alert" className={alertClass}>
            {errors.categoryId.message}
          </p>
        )}
      </fieldset>

      <div className="flex flex-col gap-2">
        <div className="flex items-baseline justify-between">
          <label htmlFor="titulo" className="text-[13px] font-semibold">
            2. Título
          </label>
          <Counter control={control} name="title" max={TITLE_MAX} />
        </div>
        <input
          id="titulo"
          type="text"
          {...register('title')}
          placeholder="Resuma em uma frase"
          className={cn(fieldClass, 'h-13 text-lg font-semibold')}
        />
        {errors.title && (
          <p role="alert" className={alertClass}>
            {errors.title.message}
          </p>
        )}
      </div>

      <div className="flex flex-col gap-2">
        <div className="flex items-baseline justify-between">
          <label htmlFor="texto" className="text-[13px] font-semibold">
            3. Texto <span className="font-normal">(opcional)</span>
          </label>
          <Counter control={control} name="body" max={BODY_MAX} />
        </div>
        <textarea
          id="texto"
          rows={6}
          {...register('body')}
          placeholder="Escreva em Markdown…"
          className={cn(fieldClass, 'resize-none py-3 text-base leading-snug font-medium')}
        />
        {errors.body && (
          <p role="alert" className={alertClass}>
            {errors.body.message}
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
