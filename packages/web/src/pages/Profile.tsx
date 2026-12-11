import { useAuth } from 'react-oidc-context'
import { Link } from 'react-router'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { useListCourses } from '@/api/generated/hooks/useListCourses'
import { Button, buttonVariants } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { canAccess, ROUTE_ROLES } from '@/features/auth'
import { ProfileEditor } from '@/features/profile'
import { cn } from '@/lib/cn'

/** The prototype's `Perfil`: the card "Seu perfil" and, for staff, "Atalhos" (AD-094 leaves "Seus dados" and "Excluir conta" out). */
export function Profile() {
  const auth = useAuth()
  const me = useGetMe()
  const courses = useListCourses()

  return (
    <>
      <title>Perfil · Fórum</title>
      <h1 className="mb-4 text-2xl font-semibold">Perfil</h1>
      <QueryState query={me}>
        {(self) => (
          <div className="flex flex-col gap-5">
            <QueryState query={courses}>
              {(list) => <ProfileEditor key={self.id} me={self} courses={list} />}
            </QueryState>
            {canAccess(ROUTE_ROLES['/moderation'], self.roles) && (
              <section className="flex flex-col border border-border bg-card shadow-2">
                <h2 className="border-b border-border bg-cat-2 px-3.5 py-2.5 font-mono text-[13px] font-bold text-cat-foreground">
                  Atalhos
                </h2>
                <div className="flex flex-col gap-3 p-3.5">
                  <p className="font-mono text-xs leading-snug text-muted-foreground">
                    Você vê estes atalhos porque tem o papel de moderação.
                  </p>
                  <Link
                    to="/moderation"
                    className={cn(buttonVariants(), 'h-13 justify-between text-[17px] no-underline')}
                  >
                    Fila de moderação
                  </Link>
                </div>
              </section>
            )}
            <Button className="self-start" onClick={() => void auth.signoutRedirect()}>
              Sair
            </Button>
          </div>
        )}
      </QueryState>
    </>
  )
}
