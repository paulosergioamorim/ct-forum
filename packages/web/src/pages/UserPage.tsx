import { useParams, useSearchParams } from 'react-router'
import { ResponseError } from '@/api/client'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { useGetUser } from '@/api/generated/hooks/useGetUser'
import { useListCourses } from '@/api/generated/hooks/useListCourses'
import { QueryState } from '@/components/ui/QueryState'
import { courseNameOf, PublicProfile } from '@/features/profile'
import { NotFound } from './NotFound'

/** `/users/:userId`: what anyone signed in sees of a user; `?como=visitante` hides the "Editar" button. */
export function UserPage() {
  const { userId = '' } = useParams()
  const [search] = useSearchParams()
  const seenAsVisitor = search.get('como') === 'visitante'
  const user = useGetUser({ path: { id: userId } })
  const me = useGetMe().data
  const courses = useListCourses().data ?? []

  // 400 is an address that is not an id at all, which no user has either
  if (ResponseError.is(user.error) && [400, 404].includes(user.error.status)) return <NotFound />
  return (
    <>
      <title>{user.data ? `@${user.data.nickname} · Fórum` : 'Perfil · Fórum'}</title>
      <QueryState query={user}>
        {(data) => (
          <PublicProfile
            user={data}
            courseName={courseNameOf(courses, data.courseId)}
            isMine={me?.id === data.id}
            hideEdit={seenAsVisitor}
          />
        )}
      </QueryState>
    </>
  )
}
