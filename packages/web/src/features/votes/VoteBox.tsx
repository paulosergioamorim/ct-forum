import { AnimatePresence, motion } from 'motion/react'
import { VoteDownIcon, VoteUpIcon } from '@/components/ui/icons'
import { cn } from '@/lib/cn'
import { SLIDE } from '@/lib/motion'
import { notify } from '@/lib/notify'
import { toProblem } from '@/lib/problem'
import { rateLimitMessage } from '@/lib/rateLimit'
import { VOTE_RATE_LIMIT_LEAD, type VoteValue, voteAction, voteRefusal } from './voteAction'
import { useVote, type VoteKind } from './votes'

type Props = { kind: VoteKind; id: string; score: number; myVote: number }

const BUTTON =
  'flex size-11 cursor-pointer items-center justify-center rounded-[5px] text-muted-foreground hover:bg-hover hover:text-foreground disabled:cursor-progress dense:size-8'

/** Up, score and down of a post or comment. Only for ACTIVE content. */
export function VoteBox({ kind, id, score, myVote }: Props) {
  const vote = useVote(
    kind,
    id,
    (error) => {
      const sentence = rateLimitMessage(error, VOTE_RATE_LIMIT_LEAD) ?? voteRefusal(toProblem(error))
      if (sentence === null) vote.reload()
      else notify.error(sentence)
    },
    () => {},
  )
  const comment = kind === 'comment' ? ' no comentário' : ''

  function click(value: VoteValue) {
    const action = voteAction(myVote, value)
    if (action.method === 'PUT') vote.put(action.value)
    else vote.remove()
  }

  return (
    <div className="inline-flex items-center rounded-md border border-border">
      <button
        type="button"
        aria-label={`Voto positivo${comment}`}
        aria-pressed={myVote === 1}
        disabled={vote.pending}
        onClick={() => click(1)}
        className={cn(BUTTON, myVote === 1 && 'bg-accent-muted text-accent hover:text-accent')}
      >
        <VoteUpIcon />
      </button>
      <span className="relative min-w-7 overflow-hidden text-center text-sm font-semibold tabular-nums">
        <span className="sr-only">Pontuação </span>
        <AnimatePresence initial={false} mode="popLayout">
          <motion.span
            key={score}
            initial={{ opacity: 0, y: myVote === -1 ? -10 : 10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={SLIDE}
            className="inline-block"
          >
            {score}
          </motion.span>
        </AnimatePresence>
      </span>
      <button
        type="button"
        aria-label={`Voto negativo${comment}`}
        aria-pressed={myVote === -1}
        disabled={vote.pending}
        onClick={() => click(-1)}
        className={cn(
          BUTTON,
          myVote === -1 && 'bg-destructive-muted text-destructive hover:text-destructive',
        )}
      >
        <VoteDownIcon />
      </button>
    </div>
  )
}
