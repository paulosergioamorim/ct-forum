import { useState } from 'react'
import { useListPendingIdentityDeletions } from '@/api/generated/hooks/useListPendingIdentityDeletions'
import type { PendingIdentityDeletionResponse } from '@/api/generated/types/PendingIdentityDeletionResponse'
import { Button, buttonVariants } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { cn } from '@/lib/cn'
import { AdminFrame } from './AdminFrame'
import { localDateTime, waitingBand } from './adminRules'
import { useDeletionConfirmation } from './deletions'
import { cardClass } from './fields'

export function DeletionsScreen() {
  const pending = useListPendingIdentityDeletions()

  return (
    <AdminFrame title="Exclusões" backTo="/admin">
      <div className="flex flex-col gap-1 border border-border bg-highlight px-3 py-2.5 text-highlight-foreground">
        <h2 className="font-mono text-xs font-bold tracking-wide uppercase">Como funciona</h2>
        <p className="text-sm leading-snug font-medium">
          1. Abra o usuário no console do Keycloak. 2. Exclua o usuário lá. 3. Volte e confirme aqui. A API
          não tem credencial do Keycloak e não exclui ninguém sozinha.
        </p>
      </div>
      <QueryState
        query={pending}
        isEmpty={(answer) => answer.items.length === 0}
        emptyMessage={
          <span className="font-sans text-xl font-semibold tracking-tight">Nenhuma exclusão pendente</span>
        }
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
    <ul className="flex flex-col gap-4.5">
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
    <article className={cn(cardClass, 'flex flex-col')}>
      <div
        className={cn(
          'flex flex-wrap items-center gap-2 border-b border-border px-3 py-2 font-mono text-xs font-bold text-cat-foreground',
          band.overdue ? 'bg-cat-4' : 'bg-highlight',
        )}
      >
        <span className="flex-1 tracking-wide uppercase">{band.text}</span>
        <span className="font-normal">{localDateTime(deletion.erasedAt)}</span>
      </div>
      <div className="flex flex-col gap-2.5 px-3.5 py-3">
        <p className="font-mono text-[13px] leading-snug break-all">sub: {deletion.sub}</p>
        <a
          href={deletion.consoleUrl}
          target="_blank"
          rel="noreferrer"
          className={cn(buttonVariants(), 'justify-between px-3 text-[13px] no-underline')}
        >
          Abrir no console
          <span aria-hidden="true">↗</span>
        </a>
        {asking ? (
          <div
            role="alertdialog"
            aria-label="Confirmar exclusão"
            className="flex flex-col gap-2 border border-border bg-background p-3"
          >
            <p className="text-[15px] leading-snug font-semibold">
              Você já excluiu este usuário no Keycloak? A confirmação não pode ser desfeita, e o usuário ainda
              poderia entrar de novo se a exclusão não tiver sido feita.
            </p>
            <div className="flex gap-2.5">
              <Button className="h-12" onClick={onBack}>
                Voltar
              </Button>
              <Button
                className="h-12 flex-1 bg-cat-4 text-cat-foreground"
                disabled={confirmation.isPending}
                onClick={confirm}
              >
                Sim, confirmar
              </Button>
            </div>
          </div>
        ) : (
          <Button variant="primary" className="h-12" onClick={onAsk}>
            Confirmar exclusão no Keycloak
          </Button>
        )}
      </div>
    </article>
  )
}
