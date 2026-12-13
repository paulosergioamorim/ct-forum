import { useForm } from 'react-hook-form'
import type { DeletionResponse } from '@/api/generated/types/DeletionResponse'
import { Button } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { cn } from '@/lib/cn'
import { cardClass, titleClass } from './cardClasses'
import { useAccountDeletion, useCancelDeletion, useRequestDeletion } from './deletion'
import {
  type DeletionValues,
  deletionResolver,
  longDate,
  scheduledSentence,
  toDeletionRequest,
} from './deletionRules'

/** The card "Excluir conta": asks for the deletion of the account, or shows and cancels the pending one. */
export function DeletionCard({ nickname }: { nickname: string }) {
  const deletion = useAccountDeletion()

  return (
    <section className={cardClass}>
      <h2 className={cn(titleClass, 'bg-cat-4')}>Excluir conta</h2>
      <div className="flex flex-col gap-3 p-3.5">
        <QueryState query={deletion}>
          {(pending) => (pending ? <Scheduled deletion={pending} /> : <RequestForm nickname={nickname} />)}
        </QueryState>
      </div>
    </section>
  )
}

function RequestForm({ nickname }: { nickname: string }) {
  const { register, handleSubmit, setValue, setError, watch, formState } = useForm<DeletionValues>({
    resolver: deletionResolver,
    defaultValues: { nickname: '', eraseContent: false },
  })
  const request = useRequestDeletion(() => setError('nickname', { message: 'O apelido não confere.' }))
  const erase = watch('eraseContent') ?? false
  const mismatch = formState.errors.nickname

  function send(values: DeletionValues) {
    if (request.isPending) return
    request.mutate(toDeletionRequest(values))
  }

  return (
    <form noValidate onSubmit={handleSubmit(send)} className="flex flex-col gap-3">
      <ul className="flex list-disc flex-col gap-1.5 pl-5 text-[15px] leading-snug font-medium">
        <li>
          Você tem <b>7 dias</b> para mudar de ideia. Até lá a conta funciona normalmente.
        </li>
        <li>
          Seus posts e comentários ficam como <b>“usuário removido”</b>, a menos que você marque apagar os
          textos.
        </li>
        <li>Seus arquivos, votos e notificações são apagados.</li>
        <li>O que a moderação removeu fica guardado por até 90 dias.</li>
      </ul>
      <button
        type="button"
        aria-pressed={erase}
        onClick={() => setValue('eraseContent', !erase)}
        className="flex min-h-13 cursor-pointer items-center gap-3 border-2 border-foreground bg-card px-3 py-1.5 text-left text-[15px] leading-tight font-semibold text-foreground"
      >
        <span
          aria-hidden="true"
          className={cn(
            'flex size-6 flex-none items-center justify-center border border-border text-base leading-none text-primary-foreground',
            erase && 'bg-primary',
          )}
        >
          {erase && '✓'}
        </span>
        Apagar também o texto dos meus posts e comentários
      </button>
      <div className="flex flex-col gap-1.5">
        <label htmlFor="confirma" className="text-[13px] font-semibold">
          Digite seu apelido ({nickname}) para confirmar
        </label>
        <input
          id="confirma"
          type="text"
          autoComplete="off"
          autoCapitalize="none"
          className="h-12 border-2 border-foreground bg-background px-3 text-base font-semibold text-foreground"
          {...register('nickname')}
        />
        {mismatch && (
          <p
            role="alert"
            className="border border-border bg-forbidden px-2.5 py-1.5 font-mono text-[13px] font-bold text-cat-foreground"
          >
            {mismatch.message}
          </p>
        )}
      </div>
      <Button type="submit" className="h-13 bg-cat-4 text-cat-foreground" disabled={request.isPending}>
        Pedir exclusão da conta
      </Button>
    </form>
  )
}

function Scheduled({ deletion }: { deletion: DeletionResponse }) {
  const cancel = useCancelDeletion()

  return (
    <>
      <div
        role="status"
        className="flex flex-col gap-2 border border-border bg-highlight px-3.5 py-3 text-highlight-foreground"
      >
        <span className="font-mono text-[13px] font-bold">Exclusão agendada</span>
        <span className="text-base leading-snug font-semibold">
          Sua conta será apagada em {longDate(deletion.effectiveAt)}.
        </span>
        <span className="text-sm leading-snug font-medium">{scheduledSentence(deletion.eraseContent)}</span>
      </div>
      <Button className="h-13" disabled={cancel.isPending} onClick={() => cancel.mutate()}>
        Cancelar exclusão
      </Button>
    </>
  )
}
