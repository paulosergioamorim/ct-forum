import { cva, type VariantProps } from 'class-variance-authority'
import type { ComponentProps } from 'react'
import { cn } from '../../lib/cn'

export const buttonVariants = cva(
  'inline-flex min-h-11 min-w-11 cursor-pointer items-center justify-center gap-2 border-2 border-foreground px-4 text-sm font-semibold active:translate-y-px',
  {
    variants: {
      variant: {
        default: 'bg-card text-foreground shadow-1',
        primary: 'bg-primary text-primary-foreground shadow-1',
        ghost: 'border-transparent bg-transparent text-foreground',
      },
      size: { default: '', icon: 'size-11 px-0' },
    },
    defaultVariants: { variant: 'default', size: 'default' },
  },
)

export function Button({
  className,
  variant,
  size,
  type = 'button',
  ...props
}: ComponentProps<'button'> & VariantProps<typeof buttonVariants>) {
  return <button type={type} className={cn(buttonVariants({ variant, size }), className)} {...props} />
}
