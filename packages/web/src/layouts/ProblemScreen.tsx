import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { buttonVariants } from '@/components/ui/button'
import { cn } from '@/lib/cn'
import { StandalonePage } from './StandalonePage'

type Props = {
  code: string
  title: string
  text: string
  address: string
  tone: 'highlight' | 'forbidden'
  icon: ReactNode
  note?: string
  children?: ReactNode
}

const fullWidth = 'min-h-13 w-full'

export function ProblemScreen({ code, title, text, address, tone, icon, note, children }: Props) {
  return (
    <StandalonePage>
      <title>{`${title} · Fórum`}</title>
      <section className="flex flex-col border border-border bg-card shadow-2">
        <div
          aria-hidden="true"
          className={cn(
            'flex items-end justify-between border-b border-border px-3.5 py-4.5 text-highlight-foreground',
            tone === 'highlight' ? 'bg-highlight' : 'bg-forbidden',
          )}
        >
          <span className="text-[96px] leading-[0.85] font-semibold tracking-tighter">{code}</span>
          {icon}
        </div>
        <div className="flex flex-col gap-3 px-3.5 pt-4 pb-4.5">
          <h1 className="text-3xl leading-tight font-semibold tracking-tight">{title}</h1>
          <p className="text-base leading-normal font-medium">{text}</p>
          <div className="border border-border bg-background px-2.5 py-2 font-mono text-[13px] break-all">
            <span className="text-muted-foreground">endereço:</span> {address}
          </div>
          {note && <p className="font-mono text-xs leading-snug text-muted-foreground">{note}</p>}
        </div>
      </section>
      <div className="mt-5.5 flex flex-col gap-3">
        <Link to="/" className={cn(buttonVariants({ variant: 'primary' }), fullWidth)}>
          Voltar ao feed
        </Link>
        <Link to="/search" className={cn(buttonVariants(), fullWidth)}>
          Buscar um post
        </Link>
        {children}
      </div>
    </StandalonePage>
  )
}
