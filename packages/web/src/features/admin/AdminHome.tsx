import { Link } from 'react-router'
import { buttonVariants } from '@/components/ui/button'
import { cn } from '@/lib/cn'
import { AdminFrame } from './AdminFrame'

const AREAS = [
  { to: '/admin/exclusion', label: 'Exclusões' },
  { to: '/admin/category', label: 'Categorias' },
  { to: '/admin/course', label: 'Cursos' },
]

export function AdminHome() {
  return (
    <AdminFrame title="Admin">
      <nav
        aria-label="Áreas de administração"
        className="flex flex-col gap-3 border border-border bg-card p-3.5 shadow-2"
      >
        {AREAS.map((area) => (
          <Link
            key={area.to}
            to={area.to}
            className={cn(buttonVariants(), 'h-13 justify-between text-[17px] no-underline')}
          >
            {area.label}
          </Link>
        ))}
      </nav>
    </AdminFrame>
  )
}
