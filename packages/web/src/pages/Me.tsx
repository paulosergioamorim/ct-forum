import { useGetMe } from '../api/generated/hooks/useGetMe'
import { toProblem } from '../lib/problem'

export function Me() {
  const { data, error, isPending, refetch } = useGetMe()
  if (isPending && !error) return <p>Carregando…</p>
  if (error) {
    return (
      <main>
        <p>{toProblem(error).detail}</p>
        <button type="button" onClick={() => void refetch()}>
          Tentar novamente
        </button>
      </main>
    )
  }
  return (
    <main>
      <p>{data?.nickname}</p>
    </main>
  )
}
