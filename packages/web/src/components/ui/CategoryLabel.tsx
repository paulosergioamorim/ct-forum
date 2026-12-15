import { cn } from '@/lib/cn'

/** The name of a category on its tint, as the label of an issue. `tone` comes from `categoryTone`. */
export function CategoryLabel({ name, tone }: { name: string; tone: string }) {
  return (
    <span
      className={cn(
        'inline-flex max-w-full flex-none items-center rounded-full px-2 text-xs leading-5 font-medium text-cat-foreground',
        tone,
      )}
    >
      <span className="truncate">{name}</span>
    </span>
  )
}
