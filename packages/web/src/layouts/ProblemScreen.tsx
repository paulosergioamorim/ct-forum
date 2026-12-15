import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { buttonVariants } from '@/components/ui/button'
import { boxClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { StandalonePage } from './StandalonePage'

type Props = {
  code: string
  title: string
  text: string
  address: string
  tone: 'attention' | 'destructive'
  icon: ReactNode
  note?: string
  children?: ReactNode
}

export function ProblemScreen({ code, title, text, address, tone, icon, note, children }: Props) {
  return (
    <StandalonePage>
      <title>{`${title} · Fórum`}</title>
      <section className={cn(boxClass, 'flex flex-col gap-4 p-5 md:p-6')}>
        <div
          aria-hidden="true"
          className={cn(
            'flex items-center justify-between',
            tone === 'attention' ? 'text-attention' : 'text-destructive',
          )}
        >
          <span className="text-5xl font-semibold tabular-nums">{code}</span>
          {icon}
        </div>
        <h1 className="text-2xl font-semibold">{title}</h1>
        <p className="text-[15px]">{text}</p>
        <div className="rounded-md bg-muted px-3 py-2 font-mono text-[13px] break-all">
          <span className="text-muted-foreground">endereço:</span> {address}
        </div>
        {note && <p className="text-[13px] text-muted-foreground">{note}</p>}
      </section>
      <div className="mt-4 flex flex-col gap-2 md:flex-row md:flex-wrap">
        <Link to="/" className={buttonVariants({ variant: 'primary' })}>
          Voltar ao feed
        </Link>
        <Link to="/search" className={buttonVariants()}>
          Buscar um post
        </Link>
        {children}
      </div>
    </StandalonePage>
  )
}
