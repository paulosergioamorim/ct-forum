import type { ReactNode } from 'react'

/** The list, and the form that creates one more: under it on a phone, on its right from 1024 px. */
export function ListWithForm({ list, form }: { list: ReactNode; form: ReactNode }) {
  return (
    <div className="flex flex-col gap-4.5 lg:grid lg:grid-cols-[minmax(0,1fr)_18rem] lg:items-start">
      <div className="flex min-w-0 flex-col gap-4.5">{list}</div>
      {form}
    </div>
  )
}
