import { useAuth } from 'react-oidc-context'
import { Link } from 'react-router'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { Button, buttonVariants } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { canAccess, ROUTE_ROLES } from '@/features/auth'
import { cn } from '@/lib/cn'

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
            {canAccess(ROUTE_ROLES['/moderation'], data.roles) && (
              <Link to="/moderation" className={cn(buttonVariants(), 'self-start no-underline')}>
                Fila de moderação
              </Link>
            )}
            <Button className="self-start" onClick={() => void auth.signoutRedirect()}>
              Sair
            </Button>
          </div>
        )}
      </QueryState>
    </>
  )
}
