import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import { Button, buttonVariants } from '@/components/ui/button'
import { cn } from '@/lib/cn'
import { bandText, isAlreadyRemoved, outcomeText, previewText, reasonChips, whenText } from './queueRules'
import { ReasonField } from './ReasonField'
import { type ReasonValues, reasonResolver } from './reasonRules'
import { useResolveCase } from './resolveCase'

const BAND = { POST: 'bg-highlight', COMMENT: 'bg-cat-4', USER: 'bg-cat-5' } as const

type Props = {
  report: ReportCaseResponse
  /** The reason form of this card is open; the queue opens one at a time. */
  acting: boolean
  onStartActing: () => void
  onStopActing: () => void
}

/** A case of the queue, as the prototype's `Moderacao` draws it. */
export function CaseCard({ report, acting, onStartActing, onStopActing }: Props) {
  const outcome = outcomeText(report)
  return (
    <article className="flex flex-col border border-border bg-card shadow-2">
      <div
        className={cn(
          'flex items-center gap-2 border-b border-border px-3 py-2 font-mono text-xs font-bold tracking-wide text-cat-foreground uppercase',
          BAND[report.targetType],
        )}
      >
        <span className="flex-1">{bandText(report)}</span>
        {outcome && <span className="border border-cat-foreground bg-white px-1.5">{outcome}</span>}
        {isAlreadyRemoved(report) && (
          <span className="border border-cat-foreground bg-white px-1.5">já removido</span>
        )}
      </div>
      <div className="flex flex-col gap-2.5 px-3.5 py-3">
        <p className="text-base leading-snug font-medium">{previewText(report)}</p>
        <ul className="flex flex-wrap gap-1.5">
          {reasonChips(report).map((chip) => (
            <li
              key={chip.label}
              className="border border-foreground bg-background px-2 py-0.5 font-mono text-xs font-bold"
            >
              {chip.label} ×{chip.count}
            </li>
          ))}
        </ul>
        <span className="font-mono text-xs text-muted-foreground">{whenText(report)}</span>
        {report.status === 'OPEN' ? (
          <OpenActions
            report={report}
            acting={acting}
            onStartActing={onStartActing}
            onStopActing={onStopActing}
          />
        ) : (
          <SeeButton postId={report.postId} />
        )}
      </div>
    </article>
  )
}

function SeeButton({ postId }: { postId: string }) {
  return (
    <Link
      to={`/posts/${postId}`}
      className={cn(buttonVariants(), 'self-start px-3 text-[13px] no-underline')}
    >
      Ver
    </Link>
  )
}

function OpenActions({ report, acting, onStartActing, onStopActing }: Props) {
  const { register, handleSubmit, formState } = useForm<ReasonValues>({
    resolver: reasonResolver,
    defaultValues: { reason: '' },
  })
  const resolution = useResolveCase(report.id)
  const canRemove = report.targetStatus === 'ACTIVE'

  const confirmRemoval = ({ reason }: ReasonValues) => resolution.removeContent(reason)

  return (
    <>
      <div className="flex flex-wrap gap-2.5">
        <SeeButton postId={report.postId} />
        <Button className="px-3 text-[13px]" disabled={resolution.pending} onClick={resolution.dismiss}>
          Dispensar
        </Button>
        {canRemove && (
          <Button
            variant="primary"
            className="flex-1 px-3 text-[13px]"
            disabled={resolution.pending}
            onClick={onStartActing}
          >
            Remover conteúdo
          </Button>
        )}
      </div>
      {canRemove && acting && (
        <form
          noValidate
          onSubmit={handleSubmit(confirmRemoval)}
          className="flex flex-col gap-2 border border-border bg-background p-3"
        >
          <ReasonField field={register('reason')} message={formState.errors.reason?.message} />
          <div className="flex gap-2.5">
            <Button className="h-12" disabled={resolution.pending} onClick={onStopActing}>
              Cancelar
            </Button>
            <Button
              type="submit"
              className="h-12 flex-1 bg-cat-4 text-cat-foreground"
              disabled={resolution.pending}
            >
              Remover e resolver
            </Button>
          </div>
        </form>
      )}
    </>
  )
}
