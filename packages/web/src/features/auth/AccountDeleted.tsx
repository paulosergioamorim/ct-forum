import { useAuth } from 'react-oidc-context'
import { Button } from '@/components/ui/button'
import { boxClass } from '@/components/ui/styles'
import { StandalonePage } from '@/layouts/StandalonePage'
import { cn } from '@/lib/cn'

/** Takes the place of every route once the account is erased; the login still works until an admin removes it. */
export function AccountDeleted() {
  const auth = useAuth()
  return (
    <StandalonePage>
      <title>Conta excluída · Fórum</title>
      <section className={cn(boxClass, 'flex flex-col gap-4 p-5 md:p-6')}>
        <h1 className="text-2xl font-semibold">Conta excluída</h1>
        <p className="text-[15px]">
          Os dados desta conta foram apagados do fórum e ela não pode mais ser usada.
        </p>
        <Button variant="primary" className="md:self-start" onClick={() => void auth.signoutRedirect()}>
          Sair
        </Button>
      </section>
    </StandalonePage>
  )
}
