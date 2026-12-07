import { Outlet } from 'react-router'
import { useGetMe } from '../api/generated/hooks/useGetMe'
import { QueryState } from '../components/QueryState'
import { StandalonePage } from '../components/StandalonePage'
import { canAccess } from '../lib/access'
import { Forbidden } from '../pages/Forbidden'

/** Lets in only the roles `getMe` says; anyone else gets the 403 page. */
export function RoleGuard({ required }: { required: readonly string[] }) {
  const me = useGetMe()
  return (
    <QueryState query={me} frame={StandalonePage}>
      {(data) =>
        canAccess(required, data.roles) ? (
          <Outlet />
        ) : (
          <Forbidden required={required} nickname={data.nickname} roles={data.roles} />
        )
      }
    </QueryState>
  )
}
