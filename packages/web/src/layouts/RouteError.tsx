import { Button } from '@/components/ui/button'
import { StandalonePage } from './StandalonePage'

/** What the router shows when a route breaks in a way no page handles itself, such as a failed render. */
export function RouteError() {
  return (
    <StandalonePage>
      <div role="alert" className="flex flex-col items-start gap-3 text-[15px]">
        <h1 className="text-2xl font-semibold">Algo deu errado</h1>
        <p>Não foi possível abrir esta página. Recarregue para tentar de novo.</p>
        <Button onClick={() => window.location.reload()}>Recarregar</Button>
      </div>
    </StandalonePage>
  )
}
