import { Link } from 'react-router'
import { ChevronRightIcon } from '@/components/ui/icons'
import { boxClass } from '@/components/ui/styles'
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
      <nav aria-label="Áreas de administração" className={cn(boxClass, 'divide-y divide-border')}>
        {AREAS.map((area) => (
          <Link
            key={area.to}
            to={area.to}
            className="flex min-h-12 items-center justify-between px-4 text-sm font-medium text-foreground no-underline first:rounded-t-[5px] last:rounded-b-[5px] hover:bg-muted"
          >
            {area.label}
            <ChevronRightIcon />
          </Link>
        ))}
      </nav>
    </AdminFrame>
  )
}
