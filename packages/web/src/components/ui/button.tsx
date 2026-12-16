import { cva, type VariantProps } from 'class-variance-authority'
import type { ComponentProps } from 'react'
import { cn } from '@/lib/cn'

export const buttonVariants = cva(
  'inline-flex min-h-11 min-w-11 cursor-pointer items-center justify-center gap-2 rounded-md border px-4 text-sm font-medium no-underline disabled:cursor-not-allowed disabled:opacity-60 dense:min-h-8 dense:min-w-8 dense:px-3',
  {
    variants: {
      variant: {
        default: 'border-border bg-muted text-foreground hover:bg-hover active:bg-border',
        primary:
          'border-transparent bg-primary text-primary-foreground hover:bg-primary-hover active:bg-primary-hover',
        danger:
          'border-border bg-muted text-destructive hover:border-transparent hover:bg-destructive hover:text-destructive-foreground active:bg-destructive',
        ghost: 'border-transparent bg-transparent text-muted-foreground hover:bg-hover hover:text-foreground',
      },
      size: { default: '', icon: 'size-11 px-0 dense:size-8 dense:px-0' },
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
