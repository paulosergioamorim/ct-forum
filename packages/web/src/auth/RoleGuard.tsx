import { lazy, Suspense } from 'react'
import { Outlet } from 'react-router'
import { useGetMe } from '../api/generated/hooks/useGetMe'
import { Loading } from '../components/Loading'
import { QueryState } from '../components/QueryState'
import { StandalonePage } from '../components/StandalonePage'
import { canAccess } from '../lib/access'

const Forbidden = lazy(() => import('../pages/Forbidden').then((m) => ({ default: m.Forbidden })))

/** Lets in only the roles `getMe` says; anyone else gets the 403 page. */
export function RoleGuard({ required }: { required: readonly string[] }) {
  const me = useGetMe()
  return (
    <QueryState query={me} frame={StandalonePage}>
      {(data) =>
        canAccess(required, data.roles) ? (
          <Outlet />
        ) : (
          <Suspense
            fallback={
              <StandalonePage>
                <Loading />
              </StandalonePage>
            }
          >
            <Forbidden required={required} nickname={data.nickname} roles={data.roles} />
          </Suspense>
        )
      }
    </QueryState>
  )
}
