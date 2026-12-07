import { useLocation } from 'react-router'
import { MissingIcon } from '../components/icons'
import { ProblemScreen } from '../components/ProblemScreen'

export function NotFound() {
  const { pathname, search } = useLocation()
  return (
    <ProblemScreen
      code="404"
      title="Página não encontrada"
      text="O endereço pode estar errado, ou o post foi apagado ou removido por quem o escreveu ou pela moderação."
      address={`${pathname}${search}`}
      tone="highlight"
      icon={<MissingIcon />}
    />
  )
}
