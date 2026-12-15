import { useForm } from 'react-hook-form'
import { Link } from 'react-router'
import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import { Button, buttonVariants } from '@/components/ui/button'
import { badgeClass, boxClass, boxTitleClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { bandText, isAlreadyRemoved, outcomeText, previewText, reasonChips, whenText } from './queueRules'
import { ReasonField } from './ReasonField'
import { type ReasonValues, reasonResolver } from './reasonRules'
import { useResolveCase } from './resolveCase'

type Props = {
  report: ReportCaseResponse
  /** The reason form of this card is open; the queue opens one at a time. */
  acting: boolean
  onStartActing: () => void
  onStopActing: () => void
}

/** A case of the queue. */
export function CaseCard({ report, acting, onStartActing, onStopActing }: Props) {
  const outcome = outcomeText(report)
  return (
    <article className={boxClass}>
      <div className={cn(boxTitleClass, 'flex flex-wrap items-center gap-2')}>
        <span className="flex-1">{bandText(report)}</span>
        {outcome && <span className={cn(badgeClass, 'border-border text-muted-foreground')}>{outcome}</span>}
        {isAlreadyRemoved(report) && (
          <span className={cn(badgeClass, 'border-destructive text-destructive')}>já removido</span>
        )}
      </div>
      <div className="flex flex-col gap-3 p-4">
        <p className="text-[15px] wrap-anywhere">{previewText(report)}</p>
        <ul className="flex flex-wrap gap-1.5">
          {reasonChips(report).map((chip) => (
            <li
              key={chip.label}
              className={cn(badgeClass, 'border-transparent bg-attention-muted text-attention')}
            >
              {chip.label} ×{chip.count}
            </li>
          ))}
        </ul>
        <span className="text-[13px] text-muted-foreground">{whenText(report)}</span>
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
    <Link to={`/posts/${postId}`} className={cn(buttonVariants(), 'self-start')}>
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
      <div className="flex flex-wrap gap-2">
        <SeeButton postId={report.postId} />
        <Button disabled={resolution.pending} onClick={resolution.dismiss}>
          Dispensar
        </Button>
        {canRemove && (
          <Button
            variant="danger"
            className="max-md:flex-1"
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
          className="flex flex-col gap-3 rounded-md bg-muted p-3"
        >
          <ReasonField field={register('reason')} message={formState.errors.reason?.message} />
          <div className="flex gap-2">
            <Button disabled={resolution.pending} onClick={onStopActing}>
              Cancelar
            </Button>
            <Button type="submit" variant="danger" className="max-md:flex-1" disabled={resolution.pending}>
              Remover e resolver
            </Button>
          </div>
        </form>
      )}
    </>
  )
}
