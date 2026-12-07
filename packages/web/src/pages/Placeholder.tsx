export function Placeholder({ title }: { title: string }) {
  return (
    <>
      <title>{`${title} · Fórum`}</title>
      <h1 className="text-2xl font-semibold">{title}</h1>
      <p className="mt-2 font-mono text-muted-foreground">Em construção</p>
    </>
  )
}
