import { VoteDownIcon, VoteUpIcon } from '@/components/ui/icons'
import { cn } from '@/lib/cn'
import { notify } from '@/lib/notify'
import { toProblem } from '@/lib/problem'
import { rateLimitMessage } from '@/lib/rateLimit'
import { VOTE_RATE_LIMIT_LEAD, type VoteValue, voteAction, voteRefusal } from './voteAction'
import { useVote, type VoteKind } from './votes'

type Props = { kind: VoteKind; id: string; score: number; myVote: number }

const BUTTON =
  'flex size-11 items-center justify-center text-foreground disabled:opacity-60 active:translate-y-px'

/** Up, score and down of a post or comment, as the captures draw them. Only for ACTIVE content. */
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
  const iconSize = kind === 'post' ? 22 : 20

  function click(value: VoteValue) {
    const action = voteAction(myVote, value)
    if (action.method === 'PUT') vote.put(action.value)
    else vote.remove()
  }

  return (
    <div className="flex flex-col gap-1">
      <div className="flex items-center self-start border border-border">
        <button
          type="button"
          aria-label={`Voto positivo${comment}`}
          aria-pressed={myVote === 1}
          disabled={vote.pending}
          onClick={() => click(1)}
          className={cn(BUTTON, myVote === 1 && 'bg-primary text-primary-foreground')}
        >
          <VoteUpIcon size={iconSize} />
        </button>
        <span className="min-w-9 text-center font-mono text-base font-bold">
          <span className="sr-only">Pontuação </span>
          {score}
        </span>
        <button
          type="button"
          aria-label={`Voto negativo${comment}`}
          aria-pressed={myVote === -1}
          disabled={vote.pending}
          onClick={() => click(-1)}
          className={cn(BUTTON, myVote === -1 && 'bg-destructive text-white')}
        >
          <VoteDownIcon size={iconSize} />
        </button>
      </div>
    </div>
  )
}
