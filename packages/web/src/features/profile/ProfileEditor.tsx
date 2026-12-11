import { useQueryClient } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { useForm } from 'react-hook-form'
import { useRemoveAvatar } from '@/api/generated/hooks/useRemoveAvatar'
import { useUpdateMe } from '@/api/generated/hooks/useUpdateMe'
import type { CourseDto } from '@/api/generated/types/CourseDto'
import type { MeResponse } from '@/api/generated/types/MeResponse'
import { Avatar } from '@/components/ui/Avatar'
import { Button } from '@/components/ui/button'
import { cn } from '@/lib/cn'
import { notify } from '@/lib/notify'
import { toProblem } from '@/lib/problem'
import { rateLimitMessage } from '@/lib/rateLimit'
import { AVATAR_ACCEPT, AvatarError, prepareAvatar } from './avatarImage'
import {
  ABOUT_MAX,
  BIO_MAX,
  type ProfileValues,
  profileResolver,
  refusalOf,
  toRequest,
  valuesOf,
} from './profileForm'
import { uploadAvatar } from './uploadAvatar'

const ME = [{ url: '/api/v1/me' }]
const USER = [{ url: '/api/v1/users/:id' }]

/** The colour of each role chip, as the prototype's `Perfil` draws them. */
const ROLE_TONE: Record<string, string> = {
  STUDENT: 'bg-cat-1',
  MODERATOR: 'bg-cat-2',
  ADMIN: 'bg-highlight text-highlight-foreground',
}

const inputClass = 'border-2 border-foreground bg-background px-3 text-foreground'
const alertClass =
  'border border-border bg-forbidden px-2.5 py-1.5 font-mono text-[13px] font-bold text-foreground'

type Props = { me: MeResponse; courses: readonly CourseDto[] }

/** The card "Seu perfil" of the prototype's `Perfil`, with the photo, `about` and `bio` added. */
export function ProfileEditor({ me, courses }: Props) {
  const queryClient = useQueryClient()
  const { register, handleSubmit, reset, setValue, setError, watch, formState } = useForm<ProfileValues>({
    resolver: profileResolver,
    defaultValues: valuesOf(me),
  })
  const { errors, isDirty } = formState
  const update = useUpdateMe()
  const removeAvatar = useRemoveAvatar()
  const [saved, setSaved] = useState(false)
  const [sending, setSending] = useState(false)
  const picker = useRef<HTMLInputElement>(null)
  const courseId = watch('courseId')
  const aboutLength = watch('about')?.length ?? 0
  const bioLength = watch('bio')?.length ?? 0

  const reload = () => {
    void queryClient.invalidateQueries({ queryKey: ME })
    void queryClient.invalidateQueries({ queryKey: USER })
  }

  function save(values: ProfileValues) {
    if (update.isPending) return
    update.mutate(
      { body: toRequest(values) },
      {
        onSuccess: (updated) => {
          reset(valuesOf(updated))
          setSaved(true)
          reload()
        },
        onError: (error) => {
          const refusal = refusalOf(error)
          if (refusal.field) setError(refusal.field, { message: refusal.sentence })
          else notify.error(rateLimitMessage(error, 'Muitas alterações.') ?? refusal.sentence)
        },
      },
    )
  }

  async function changePhoto(file: File | undefined) {
    if (!file || sending) return
    setSending(true)
    try {
      await uploadAvatar(await prepareAvatar(file))
      reload()
      notify.success('Foto atualizada.')
    } catch (error) {
      notify.error(
        error instanceof AvatarError
          ? error.message
          : (rateLimitMessage(error, 'Muitas fotos enviadas.') ?? toProblem(error).detail),
      )
    } finally {
      setSending(false)
      if (picker.current) picker.current.value = ''
    }
  }

  function removePhoto() {
    removeAvatar.mutate(undefined, {
      onSuccess: () => {
        reload()
        notify.success('Foto removida.')
      },
      onError: (error) => notify.error(toProblem(error).detail),
    })
  }

  return (
    <form
      noValidate
      onSubmit={handleSubmit(save)}
      onChange={() => setSaved(false)}
      className="flex flex-col border border-border bg-card shadow-2"
    >
      <h2 className="border-b border-border bg-cat-1 px-3.5 py-2.5 font-mono text-[13px] font-bold text-cat-foreground">
        Seu perfil
      </h2>
      <div className="flex flex-col gap-3 p-3.5">
        <div className="flex items-center gap-3">
          <Avatar
            nickname={me.nickname}
            avatarUrl={me.avatarUrl}
            className="size-14 border border-border bg-cat-1 text-2xl font-semibold text-cat-foreground"
          />
          <div className="flex min-w-0 flex-col gap-1.5">
            <span className="truncate text-xl font-semibold tracking-tight">@{me.nickname}</span>
            <div className="flex flex-wrap gap-1.5">
              {me.roles.map((role) => (
                <span
                  key={role}
                  className={cn(
                    'border border-foreground px-1.5 py-0.5 font-mono text-[11px] font-bold text-cat-foreground',
                    ROLE_TONE[role] ?? 'bg-cat-1',
                  )}
                >
                  {role}
                </span>
              ))}
            </div>
          </div>
        </div>

        <div className="flex flex-col gap-1.5">
          <label htmlFor="apelido" className="text-[13px] font-semibold">
            Apelido
          </label>
          <input
            id="apelido"
            type="text"
            className={cn(inputClass, 'h-12 text-[17px] font-semibold')}
            {...register('nickname')}
          />
          {errors.nickname && (
            <p role="alert" className={alertClass}>
              {errors.nickname.message}
            </p>
          )}
        </div>

        <fieldset className="flex flex-col gap-2 border-0 p-0">
          <legend className="mb-2 p-0 text-[13px] font-semibold">Curso</legend>
          <div className="flex flex-wrap gap-2">
            {courses.map((course) => {
              const on = courseId === course.id
              return (
                <button
                  key={course.id}
                  type="button"
                  aria-pressed={on}
                  onClick={() => setValue('courseId', course.id, { shouldDirty: true })}
                  className={cn(
                    'min-h-11 cursor-pointer border-2 border-foreground px-3 py-1 text-left text-xs font-semibold',
                    on ? 'bg-primary text-primary-foreground' : 'bg-card text-foreground shadow-1',
                  )}
                >
                  {course.name}
                </button>
              )
            })}
          </div>
        </fieldset>

        <div className="flex flex-wrap gap-2">
          <input
            ref={picker}
            type="file"
            accept={AVATAR_ACCEPT}
            className="sr-only"
            aria-label="Escolher foto"
            tabIndex={-1}
            onChange={(event) => void changePhoto(event.target.files?.[0])}
          />
          <Button disabled={sending} onClick={() => picker.current?.click()}>
            {sending ? 'Enviando…' : 'Trocar foto'}
          </Button>
          {me.avatarUrl && (
            <Button disabled={sending || removeAvatar.isPending} onClick={removePhoto}>
              Remover foto
            </Button>
          )}
        </div>

        <div className="flex flex-col gap-1.5">
          <label htmlFor="sobre" className="text-[13px] font-semibold">
            Sobre você
          </label>
          <input
            id="sobre"
            type="text"
            maxLength={ABOUT_MAX}
            className={cn(inputClass, 'h-12 text-[15px] font-medium')}
            {...register('about')}
          />
          <span className="font-mono text-xs text-muted-foreground">
            {aboutLength}/{ABOUT_MAX}
          </span>
          {errors.about && (
            <p role="alert" className={alertClass}>
              {errors.about.message}
            </p>
          )}
        </div>

        <div className="flex flex-col gap-1.5">
          <label htmlFor="bio" className="text-[13px] font-semibold">
            Bio (Markdown)
          </label>
          <textarea
            id="bio"
            rows={6}
            maxLength={BIO_MAX}
            className={cn(inputClass, 'py-2.5 text-[15px] font-medium')}
            {...register('bio')}
          />
          <span className="font-mono text-xs text-muted-foreground">
            {bioLength}/{BIO_MAX}
          </span>
          {errors.bio && (
            <p role="alert" className={alertClass}>
              {errors.bio.message}
            </p>
          )}
        </div>

        <Button variant="primary" type="submit" className="h-13" disabled={update.isPending}>
          Salvar alterações
        </Button>
        {saved && !isDirty && (
          <p
            role="status"
            className="border border-border bg-cat-5 px-2.5 py-1.5 font-mono text-[13px] font-bold text-cat-foreground"
          >
            Perfil atualizado.
          </p>
        )}
      </div>
    </form>
  )
}
