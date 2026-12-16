import { Outlet } from 'react-router'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { QueryState } from '@/components/ui/QueryState'
import { StandalonePage } from '@/layouts/StandalonePage'
import { canAccess } from './access'
import { Forbidden } from './Forbidden'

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
