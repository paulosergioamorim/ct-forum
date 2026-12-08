import { useState } from 'react'
import { Link } from 'react-router'
import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import { Button, buttonVariants } from '@/components/ui/button'
import { cn } from '@/lib/cn'
import { bandText, isAlreadyRemoved, outcomeText, previewText, reasonChips, whenText } from './queueRules'
import { ReasonField } from './ReasonField'
import { validReason } from './reasonRules'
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
  const [reason, setReason] = useState('')
  const [invalid, setInvalid] = useState(false)
  const [refused, setRefused] = useState<string | null>(null)
  const resolution = useResolveCase(report.id, setRefused)
  const canRemove = report.targetStatus === 'ACTIVE'

  const dismiss = () => {
    setRefused(null)
    resolution.dismiss()
  }
  const confirmRemoval = () => {
    const valid = validReason(reason)
    setInvalid(valid === null)
    if (valid === null) return
    setRefused(null)
    resolution.removeContent(valid)
  }

  return (
    <>
      <div className="flex flex-wrap gap-2.5">
        <SeeButton postId={report.postId} />
        <Button className="px-3 text-[13px]" disabled={resolution.pending} onClick={dismiss}>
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
        <div className="flex flex-col gap-2 border border-border bg-background p-3">
          <ReasonField
            value={reason}
            onChange={(value) => {
              setReason(value)
              setInvalid(false)
            }}
            invalid={invalid}
          />
          <div className="flex gap-2.5">
            <Button className="h-12" disabled={resolution.pending} onClick={onStopActing}>
              Cancelar
            </Button>
            <Button
              className="h-12 flex-1 bg-cat-4 text-cat-foreground"
              disabled={resolution.pending}
              onClick={confirmRemoval}
            >
              Remover e resolver
            </Button>
          </div>
        </div>
      )}
      {refused && (
        <p
          role="alert"
          className="border border-border bg-highlight px-2.5 py-1.5 font-mono text-[13px] font-bold text-highlight-foreground"
        >
          {refused}
        </p>
      )}
    </>
  )
}
