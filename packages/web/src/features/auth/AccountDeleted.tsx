import { useAuth } from 'react-oidc-context'
import { Button } from '@/components/ui/button'
import { StandalonePage } from '@/layouts/StandalonePage'

/** Takes the place of every route once the account is erased; the login still works until an admin removes it. */
export function AccountDeleted() {
  const auth = useAuth()
  return (
    <StandalonePage>
      <title>Conta excluída · Fórum</title>
      <section className="flex flex-col gap-3 border border-border bg-card p-3.5 shadow-2">
        <h1 className="text-3xl leading-tight font-semibold tracking-tight">Conta excluída</h1>
        <p className="text-base leading-normal font-medium">
          Os dados desta conta foram apagados do fórum e ela não pode mais ser usada.
        </p>
        <Button variant="primary" className="min-h-13 w-full" onClick={() => void auth.signoutRedirect()}>
          Sair
        </Button>
      </section>
    </StandalonePage>
  )
}
