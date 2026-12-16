import { useState } from 'react'
import { useListPendingIdentityDeletions } from '@/api/generated/hooks/useListPendingIdentityDeletions'
import type { PendingIdentityDeletionResponse } from '@/api/generated/types/PendingIdentityDeletionResponse'
import { Button, buttonVariants } from '@/components/ui/button'
import { ExternalIcon } from '@/components/ui/icons'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass, boxTitleClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { AdminFrame } from './AdminFrame'
import { localDateTime, waitingBand } from './adminRules'
import { useDeletionConfirmation } from './deletions'

export function DeletionsScreen() {
  const pending = useListPendingIdentityDeletions()

  return (
    <AdminFrame title="Exclusões" backTo="/admin">
      <div className="flex flex-col gap-1 rounded-md bg-accent-muted px-4 py-3 text-sm">
        <h2 className="font-semibold">Como funciona</h2>
        <p className="max-w-[75ch]">
          1. Abra o usuário no console do Keycloak. 2. Exclua o usuário lá. 3. Volte e confirme aqui. A API
          não tem credencial do Keycloak e não exclui ninguém sozinha.
        </p>
      </div>
      <QueryState
        query={pending}
        isEmpty={(answer) => answer.items.length === 0}
        emptyMessage={<span className="text-base font-semibold">Nenhuma exclusão pendente</span>}
      >
        {(answer) => <PendingList items={answer.items} />}
      </QueryState>
    </AdminFrame>
  )
}

/** One question is open at a time. */
function PendingList({ items }: { items: readonly PendingIdentityDeletionResponse[] }) {
  const [askingSub, setAskingSub] = useState<string | null>(null)

  return (
    <ul className="flex flex-col gap-4">
      {items.map((item) => (
        <li key={item.sub}>
          <PendingCard
            deletion={item}
            asking={item.sub === askingSub}
            onAsk={() => setAskingSub(item.sub)}
            onBack={() => setAskingSub(null)}
          />
        </li>
      ))}
    </ul>
  )
}

type CardProps = {
  deletion: PendingIdentityDeletionResponse
  asking: boolean
  onAsk: () => void
  onBack: () => void
}

function PendingCard({ deletion, asking, onAsk, onBack }: CardProps) {
  const band = waitingBand(deletion.erasedAt)
  const confirmation = useDeletionConfirmation()
  const confirm = () => confirmation.mutate({ path: { sub: deletion.sub } })

  return (
    <article className={boxClass}>
      <div
        className={cn(
          boxTitleClass,
          'flex flex-wrap items-center gap-2',
          band.overdue ? 'bg-destructive-muted text-destructive' : 'bg-attention-muted text-attention',
        )}
      >
        <span className="flex-1">{band.text}</span>
        <span className="text-[13px] font-normal">{localDateTime(deletion.erasedAt)}</span>
      </div>
      <div className="flex flex-col items-start gap-3 p-4 max-md:items-stretch">
        <p className="font-mono text-[13px] break-all">sub: {deletion.sub}</p>
        <a href={deletion.consoleUrl} target="_blank" rel="noreferrer" className={buttonVariants()}>
          Abrir no console
          <ExternalIcon />
        </a>
        {asking ? (
          <div
            role="alertdialog"
            aria-label="Confirmar exclusão"
            className="flex flex-col gap-3 rounded-md bg-muted p-4"
          >
            <p className="max-w-[75ch] text-sm font-medium">
              Você já excluiu este usuário no Keycloak? A confirmação não pode ser desfeita, e o usuário ainda
              poderia entrar de novo se a exclusão não tiver sido feita.
            </p>
            <div className="flex gap-2">
              <Button onClick={onBack}>Voltar</Button>
              <Button
                variant="danger"
                className="max-md:flex-1"
                disabled={confirmation.isPending}
                onClick={confirm}
              >
                Sim, confirmar
              </Button>
            </div>
          </div>
        ) : (
          <Button variant="primary" onClick={onAsk}>
            Confirmar exclusão no Keycloak
          </Button>
        )}
      </div>
    </article>
  )
}
