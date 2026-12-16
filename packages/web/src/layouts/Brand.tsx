/** The mark and the name of the app, at the top of every page. */
export function Brand() {
  return (
    <span className="flex items-center gap-2.5 text-foreground">
      <span className="flex size-8 items-center justify-center rounded-md bg-foreground text-sm font-semibold text-background">
        CT
      </span>
      <span className="text-base font-semibold">Fórum</span>
    </span>
  )
}
