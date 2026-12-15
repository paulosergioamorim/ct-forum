import { cn } from '@/lib/cn'

/** The bordered box every card, list and panel is drawn in. */
export const boxClass = 'rounded-md border border-border bg-card'

/** The grey title bar of a box. */
export const boxTitleClass = 'rounded-t-md border-b border-border bg-muted px-4 py-3 text-sm font-semibold'

/** An input or a textarea; 16 px on a phone, or iOS zooms into the field. */
export const fieldClass =
  'rounded-md border border-input bg-background px-3 text-base text-foreground placeholder:text-muted-foreground dense:text-sm'

/** The sentence of a refused field, under it. */
export const fieldErrorClass = 'text-[13px] font-medium text-destructive'

/** A word about the state of something, in a pill. */
export const badgeClass =
  'inline-flex flex-none items-center rounded-full border px-2 text-xs leading-5 font-medium whitespace-nowrap'

/** The title row of a screen: the top bar of the app on a phone, a plain heading from 768 px. */
export const pageBarClass =
  'sticky top-0 z-20 -mx-4 -mt-4 flex items-center gap-2 border-b border-border bg-muted px-4 py-2.5 md:static md:m-0 md:border-0 md:bg-transparent md:p-0'

export const pageTitleClass = 'flex-1 text-xl font-semibold'

/** A box of rows with a line between them; its corners clip the tint of the first and the last row. */
export const listClass = `${boxClass} divide-y divide-border [&>*:first-child>*]:rounded-t-[5px] [&>*:last-child>*]:rounded-b-[5px]`

/** What a screen says when it has nothing to show. */
export const emptyClass = `${boxClass} flex flex-col items-center gap-1 px-4 py-12 text-center text-sm text-muted-foreground`

/** One option among many that are all in sight: a course, a category. */
export const chipClass = (on: boolean) =>
  cn(
    'min-h-11 max-w-full cursor-pointer rounded-full border px-3.5 py-1 text-left text-sm wrap-anywhere disabled:cursor-not-allowed disabled:opacity-50 dense:min-h-8 dense:px-3',
    on
      ? 'border-accent bg-accent-muted font-medium text-accent'
      : 'border-border bg-card text-foreground enabled:hover:bg-hover',
  )
