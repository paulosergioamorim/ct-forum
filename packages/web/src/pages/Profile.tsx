import { useAuth } from 'react-oidc-context'
import { Button } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { useGetMe } from '../api/generated/hooks/useGetMe'

export function Profile() {
  const auth = useAuth()
  const me = useGetMe()

  return (
    <>
      <title>Perfil · Fórum</title>
      <h1 className="text-2xl font-semibold">Perfil</h1>
      <QueryState query={me}>
        {(data) => (
          <div className="mt-4 flex flex-col gap-3">
            <p className="font-mono text-lg font-bold">@{data.nickname}</p>
            <p className="font-mono text-muted-foreground">{data.roles.join(', ')}</p>
            <Button className="self-start" onClick={() => void auth.signoutRedirect()}>
              Sair
            </Button>
          </div>
        )}
      </QueryState>
    </>
  )
}
