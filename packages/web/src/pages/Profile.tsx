import { useAuth } from 'react-oidc-context'
import { Link } from 'react-router'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { useListCourses } from '@/api/generated/hooks/useListCourses'
import { Button, buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { QueryState } from '@/components/ui/QueryState'
import { DataCard, DeletionCard } from '@/features/account'
import { canAccess, ROUTE_ROLES } from '@/features/auth'
import { ProfileEditor } from '@/features/profile'
import { ThemeToggle } from '@/features/theme'
import { cn } from '@/lib/cn'

/** The prototype's `Perfil`: "Seu perfil", "Atalhos" for staff, and the two LGPD cards (AD-101). */
export function Profile() {
  const auth = useAuth()
  const me = useGetMe()
  const courses = useListCourses()

  return (
    <>
      <title>Perfil · Fórum</title>
      <div className="sticky top-0 z-10 -mx-4 -mt-4 mb-4 flex items-center gap-2.5 border-b border-border bg-card px-4 py-3 lg:static lg:m-0 lg:mb-4 lg:border-0 lg:bg-transparent lg:p-0">
        <Link
          to="/"
          aria-label="Voltar ao feed"
          className={cn(buttonVariants({ size: 'icon' }), 'no-underline lg:hidden')}
        >
          <ArrowLeftIcon />
        </Link>
        <h1 className="flex-1 text-[22px] font-semibold tracking-tight">Perfil</h1>
        <div className="lg:hidden">
          <ThemeToggle />
        </div>
      </div>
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
            <DataCard />
            <DeletionCard nickname={self.nickname} />
            <Button className="self-start" onClick={() => void auth.signoutRedirect()}>
              Sair
            </Button>
          </div>
        )}
      </QueryState>
    </>
  )
}
