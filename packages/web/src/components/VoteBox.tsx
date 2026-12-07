import { useState } from 'react'
import { useVote, type VoteKind } from '@/api/votes'
import { VoteDownIcon, VoteUpIcon } from '@/components/ui/icons'
import { cn } from '@/lib/cn'
import { toProblem } from '@/lib/problem'
import { isContentRemoved, type VoteValue, voteAction, voteRefusal } from '@/lib/voteAction'

type Props = { kind: VoteKind; id: string; score: number; myVote: number }

const BUTTON =
  'flex size-11 items-center justify-center text-foreground disabled:opacity-60 active:translate-y-px'

/** Up, score and down of a post or comment, as the captures draw them. Only for ACTIVE content. */
export function VoteBox({ kind, id, score, myVote }: Props) {
  const [message, setMessage] = useState<string | null>(null)
  const vote = useVote(
    kind,
    id,
    (error) => {
      const problem = toProblem(error)
      if (isContentRemoved(problem)) {
        setMessage(null)
        vote.reload()
      } else setMessage(voteRefusal(problem))
    },
    () => setMessage(null),
  )
  const comment = kind === 'comment' ? ' no comentário' : ''
  const iconSize = kind === 'post' ? 22 : 20

  function click(value: VoteValue) {
    setMessage(null)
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
      {message && (
        <p role="alert" className="font-mono text-xs font-bold text-destructive">
          {message}
        </p>
      )}
    </div>
  )
}
