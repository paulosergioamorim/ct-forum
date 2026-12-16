import { useForm } from 'react-hook-form'
import type { DeletionResponse } from '@/api/generated/types/DeletionResponse'
import { Button } from '@/components/ui/button'
import { CheckIcon } from '@/components/ui/icons'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass, boxTitleClass, fieldClass, fieldErrorClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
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
    <section className={boxClass}>
      <h2 className={cn(boxTitleClass, 'text-destructive')}>Excluir conta</h2>
      <div className="flex flex-col gap-3 p-4">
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
    <form noValidate onSubmit={handleSubmit(send)} className="flex flex-col gap-4">
      <ul className="flex max-w-[75ch] list-disc flex-col gap-1.5 pl-5 text-sm">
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
        className="flex min-h-11 cursor-pointer items-center gap-2.5 self-start rounded-md text-left text-sm font-medium text-foreground"
      >
        <span
          aria-hidden="true"
          className={cn(
            'flex size-4.5 flex-none items-center justify-center rounded-sm border text-primary-foreground',
            erase ? 'border-primary bg-primary' : 'border-input',
          )}
        >
          {erase && <CheckIcon size={14} />}
        </span>
        Apagar também o texto dos meus posts e comentários
      </button>
      <div className="flex flex-col gap-1.5">
        <label htmlFor="confirma" className="text-sm font-semibold">
          Digite seu apelido ({nickname}) para confirmar
        </label>
        <input
          id="confirma"
          type="text"
          autoComplete="off"
          autoCapitalize="none"
          className={cn(fieldClass, 'h-11 dense:h-9 dense:max-w-sm')}
          {...register('nickname')}
        />
        {mismatch && (
          <p role="alert" className={fieldErrorClass}>
            {mismatch.message}
          </p>
        )}
      </div>
      <Button type="submit" variant="danger" className="dense:self-start" disabled={request.isPending}>
        Pedir exclusão da conta
      </Button>
    </form>
  )
}

function Scheduled({ deletion }: { deletion: DeletionResponse }) {
  const cancel = useCancelDeletion()

  return (
    <>
      <div role="status" className="flex flex-col gap-1 rounded-md bg-attention-muted px-4 py-3 text-sm">
        <span className="font-semibold text-attention">Exclusão agendada</span>
        <span className="font-medium">Sua conta será apagada em {longDate(deletion.effectiveAt)}.</span>
        <span className="text-muted-foreground">{scheduledSentence(deletion.eraseContent)}</span>
      </div>
      <Button className="dense:self-start" disabled={cancel.isPending} onClick={() => cancel.mutate()}>
        Cancelar exclusão
      </Button>
    </>
  )
}
