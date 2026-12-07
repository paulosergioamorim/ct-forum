import { lazy, Suspense } from 'react'
import { Outlet } from 'react-router'
import { Loading } from '@/components/ui/Loading'
import { QueryState } from '@/components/ui/QueryState'
import { StandalonePage } from '@/layouts/StandalonePage'
import { canAccess } from '@/lib/access'
import { useGetMe } from '../api/generated/hooks/useGetMe'

const Forbidden = lazy(() => import('@/pages/Forbidden').then((m) => ({ default: m.Forbidden })))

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
