import { useAuth } from 'react-oidc-context'
import { useLocation } from 'react-router'
import { LockIcon } from '../components/icons'
import { ProblemScreen } from '../components/ProblemScreen'
import { Button } from '../components/ui/button'
import { areaName } from '../lib/access'

type Props = { required: readonly string[]; nickname: string; roles: readonly string[] }

export function Forbidden({ required, nickname, roles }: Props) {
  const auth = useAuth()
  const { pathname, search } = useLocation()
  return (
    <ProblemScreen
      code="403"
      title="Sem permissão"
      text={`Esta área é ${areaName(required)}. Você está conectado, mas sua conta não tem acesso a ela.`}
      address={`${pathname}${search}`}
      tone="forbidden"
      icon={<LockIcon />}
      note={`Conectado como @${nickname} · papel ${roles.join(', ')}. Se você deveria ter acesso, fale com a coordenação do fórum.`}
    >
      <Button className="min-h-13 w-full" onClick={() => void auth.signoutRedirect()}>
        Entrar com outra conta
      </Button>
    </ProblemScreen>
  )
}
