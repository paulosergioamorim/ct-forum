import { useQueryClient } from '@tanstack/react-query'
import { AnimatePresence } from 'motion/react'
import { type MouseEvent, useRef, useState } from 'react'
import { type Control, useForm, useWatch } from 'react-hook-form'
import { useNavigate } from 'react-router'
import { useCreatePost } from '@/api/generated/hooks/useCreatePost'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { Button } from '@/components/ui/button'
import { ConfirmDialog } from '@/components/ui/ConfirmDialog'
import { EnterItem } from '@/components/ui/EnterItem'
import { CloseIcon, PlusIcon } from '@/components/ui/icons'
import { MarkdownHelp } from '@/components/ui/MarkdownHelp'
import { QueryState } from '@/components/ui/QueryState'
import {
  badgeClass,
  boxClass,
  chipClass,
  fieldClass,
  fieldErrorClass,
  pageBarClass,
  pageTitleClass,
} from '@/components/ui/styles'
import {
  ACCEPTED_TYPES,
  admit,
  altFieldOf,
  BODY_MAX,
  badgeOf,
  canUse,
  contentTypeOf,
  DESCRIPTION_FAILED,
  describeAttachments,
  descriptionsOf,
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
  takesDescription,
  toRequest,
  uploadAttachment,
  uploadFailure,
} from '@/features/new-post'
import { ThemeToggle } from '@/features/theme'
import { cn } from '@/lib/cn'
import { notify } from '@/lib/notify'

const POSTS = [{ url: '/api/v1/posts' }]
const CATEGORY_POSTS = [{ url: '/api/v1/categories/:categoryId/posts' }]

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
  ready: 'border-success text-success',
  uploading: 'border-border text-muted-foreground',
  error: 'border-destructive text-destructive',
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
    <span className="text-xs text-muted-foreground tabular-nums">
      {(value ?? '').length}/{max}
    </span>
  )
}

type Close = (event: MouseEvent<HTMLButtonElement>) => void

function Header({ onClose }: { onClose: Close }) {
  return (
    <div className={pageBarClass}>
      <Button size="icon" variant="ghost" aria-label="Fechar e voltar ao feed" onClick={onClose}>
        <CloseIcon />
      </Button>
      <h1 className={pageTitleClass}>Novo post</h1>
      <div className="md:hidden">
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
  const { register, handleSubmit, setValue, getValues, unregister, control, formState } =
    useForm<NewPostValues>({
      resolver: newPostResolver,
      defaultValues: { categoryId: '', title: '', body: '', alts: {} },
    })
  const { errors } = formState
  const categoryId = useWatch({ control, name: 'categoryId' })
  const [asking, setAsking] = useState(false)
  const [files, setFiles] = useState<FileRow[]>([])
  const [videoMessage, setVideoMessage] = useState(false)
  /** The button that asked to leave: the focus goes back to it when the question is closed. */
  const opener = useRef<HTMLButtonElement>(null)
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
    unregister(altFieldOf(row.key))
    setFiles((rows) => rows.filter((other) => other.key !== row.key))
    setVideoMessage(false)
  }

  const uploading = files.some((row) => row.state === 'uploading')
  const ready = files.filter((row) => row.state === 'ready')
  const full = files.length >= MAX_FILES

  const leave = () => void navigate('/')
  const close: Close = (event) => {
    if (!isDirty(getValues(), files.length)) return leave()
    opener.current = event.currentTarget
    setAsking(true)
  }

  async function publish(values: NewPostValues) {
    if (create.isPending || uploading) return
    try {
      await describeAttachments(descriptionsOf(ready, values.alts))
    } catch {
      return notify.error(DESCRIPTION_FAILED)
    }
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
        <legend className="mb-2 p-0 text-sm font-semibold">1. Categoria</legend>
        <QueryState query={categories}>
          {(list) => (
            <div className="flex flex-wrap gap-2">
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
                    className={chipClass(on)}
                  >
                    {category.name}
                  </button>
                )
              })}
            </div>
          )}
        </QueryState>
        {errors.categoryId && (
          <p role="alert" className={fieldErrorClass}>
            {errors.categoryId.message}
          </p>
        )}
      </fieldset>

      <div className="flex flex-col gap-2">
        <div className="flex items-baseline justify-between">
          <label htmlFor="titulo" className="text-sm font-semibold">
            2. Título
          </label>
          <Counter control={control} name="title" max={TITLE_MAX} />
        </div>
        <input
          id="titulo"
          type="text"
          {...register('title')}
          placeholder="Resuma em uma frase"
          className={cn(fieldClass, 'h-11 dense:h-9')}
        />
        {errors.title && (
          <p role="alert" className={fieldErrorClass}>
            {errors.title.message}
          </p>
        )}
      </div>

      <div className="flex flex-col gap-2">
        <div className="flex items-baseline justify-between">
          <div className="flex items-center gap-1">
            <label htmlFor="texto" className="text-sm font-semibold">
              3. Texto <span className="font-normal">(opcional)</span>
            </label>
            <MarkdownHelp />
          </div>
          <Counter control={control} name="body" max={BODY_MAX} />
        </div>
        <textarea
          id="texto"
          rows={8}
          {...register('body')}
          placeholder="Escreva em Markdown…"
          className={cn(fieldClass, 'min-h-40 resize-y py-2')}
        />
        {errors.body && (
          <p role="alert" className={fieldErrorClass}>
            {errors.body.message}
          </p>
        )}
        <p className="text-[13px] text-muted-foreground">
          Markdown: **negrito**, listas, tabelas e código. Sem HTML, sem imagens no texto (use anexos) e links
          só com http, https ou mailto.
        </p>
      </div>

      <div className="flex flex-col gap-2.5">
        <div className="flex items-baseline justify-between">
          <span className="text-sm font-semibold">
            4. Anexos <span className="font-normal">(opcional)</span>
          </span>
          <span className="text-xs text-muted-foreground tabular-nums">
            {files.length}/{MAX_FILES} · 1 vídeo no máximo
          </span>
        </div>
        <AnimatePresence>
          {files.map((row) => (
            <EnterItem key={row.key} className={cn(boxClass, 'flex flex-col')}>
              <div className="flex items-center gap-2 py-2 pr-2 pl-3">
                <div className="min-w-0 flex-1 text-sm">
                  <div className="truncate font-medium">{row.name}</div>
                  <div className="text-xs text-muted-foreground">{formatFileSize(row.size)}</div>
                </div>
                <span className={cn(badgeClass, badgeTone[row.state])}>{badgeOf(row)}</span>
                <Button
                  size="icon"
                  variant="ghost"
                  aria-label={`Remover ${row.name}`}
                  onClick={() => removeFile(row)}
                >
                  <CloseIcon />
                </Button>
              </div>
              {takesDescription(row.type) && (
                <div className="flex flex-col gap-1 px-3 pb-3">
                  <label htmlFor={`alt-${row.key}`} className="text-xs font-medium">
                    Descrição da imagem (alt)
                  </label>
                  <input
                    id={`alt-${row.key}`}
                    type="text"
                    {...register(altFieldOf(row.key))}
                    placeholder="O que a imagem mostra, para quem não a vê"
                    className={cn(fieldClass, 'h-11 dense:h-9')}
                  />
                  {errors.alts?.[`k${row.key}`] && (
                    <p role="alert" className={fieldErrorClass}>
                      {errors.alts[`k${row.key}`]?.message}
                    </p>
                  )}
                </div>
              )}
              {row.state === 'uploading' && (
                <div
                  role="progressbar"
                  aria-label={`Envio de ${row.name}`}
                  aria-valuenow={row.pct}
                  aria-valuemin={0}
                  aria-valuemax={100}
                  className="mx-3 mb-3 h-1.5 overflow-hidden rounded-full bg-border"
                >
                  <div
                    className="h-full origin-left rounded-full bg-primary transition-transform duration-200 motion-reduce:transition-none"
                    style={{ transform: `scaleX(${row.pct / 100})` }}
                  />
                </div>
              )}
              {row.state === 'error' && (
                <p role="alert" className={cn(fieldErrorClass, 'px-3 pb-3')}>
                  {row.error}
                </p>
              )}
            </EnterItem>
          ))}
        </AnimatePresence>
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
          className="border-dashed bg-transparent"
          disabled={full}
          onClick={() => picker.current?.click()}
        >
          {!full && <PlusIcon size={16} />}
          {full ? 'Limite de 5 anexos atingido' : 'Adicionar arquivo'}
        </Button>
        {videoMessage && (
          <p role="alert" className={fieldErrorClass}>
            {ONE_VIDEO_MESSAGE}
          </p>
        )}
        <p className="text-[13px] text-muted-foreground">{LOCATION_NOTICE}</p>
      </div>

      <div className="sticky bottom-0 z-10 -mx-4 -mb-4 mt-auto flex gap-2 border-t border-border bg-background px-4 py-3 md:mx-0 md:-mb-6 md:justify-end md:px-0 md:py-4">
        <Button onClick={close}>Cancelar</Button>
        <Button
          type="submit"
          variant="primary"
          className="max-md:flex-1"
          disabled={create.isPending || uploading}
        >
          Publicar
        </Button>
      </div>

      <AnimatePresence onExitComplete={() => opener.current?.focus()}>
        {asking && (
          <ConfirmDialog
            title="Descartar este post?"
            cancelLabel="Voltar"
            confirmLabel="Descartar"
            onCancel={() => setAsking(false)}
            onConfirm={leave}
          />
        )}
      </AnimatePresence>
    </form>
  )
}
