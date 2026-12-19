import { pageBarClass, pageTitleClass } from '@/components/ui/styles'
import { EmailSection } from '@/features/settings'

export function SettingsPage() {
  return (
    <>
      <title>Configurações · Fórum</title>
      <div className="flex flex-1 flex-col gap-4">
        <div className={pageBarClass}>
          <h1 className={pageTitleClass}>Configurações</h1>
        </div>
        <EmailSection />
      </div>
    </>
  )
}
