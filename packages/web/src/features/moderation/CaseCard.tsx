import { Link } from 'react-router'
import type { ReportCaseResponse } from '@/api/generated/types/ReportCaseResponse'
import { buttonVariants } from '@/components/ui/button'
import { cn } from '@/lib/cn'
import { bandText, isAlreadyRemoved, outcomeText, previewText, reasonChips, whenText } from './queueRules'

const BAND = { POST: 'bg-highlight', COMMENT: 'bg-cat-4', USER: 'bg-cat-5' } as const

/** A case of the queue, as the prototype's `Moderacao` draws it. */
export function CaseCard({ report }: { report: ReportCaseResponse }) {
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
        <div className="flex flex-wrap gap-2.5">
          <Link to={`/posts/${report.postId}`} className={cn(buttonVariants(), 'no-underline')}>
            Ver
          </Link>
        </div>
      </div>
    </article>
  )
}
