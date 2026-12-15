import { useId } from 'react'
import type { CourseDto } from '@/api/generated/types/CourseDto'
import { chipClass, fieldClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { FieldError } from './fields'

type DescriptionProps = React.ComponentProps<'textarea'> & { error: string | undefined }

export function DescriptionField({ error, ...textarea }: DescriptionProps) {
  const id = useId()
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-sm font-semibold">
        Descrição
      </label>
      <textarea id={id} rows={3} className={cn(fieldClass, 'py-2')} {...textarea} />
      <FieldError message={error} />
    </div>
  )
}

type ChipsProps = {
  courses: readonly CourseDto[]
  selected: readonly string[]
  onChange: (selected: string[]) => void
}

/** One chip per course, on or off; with none on the category is open to everyone. */
export function CourseChips({ courses, selected, onChange }: ChipsProps) {
  const toggle = (id: string) =>
    onChange(selected.includes(id) ? selected.filter((other) => other !== id) : [...selected, id])

  return (
    <fieldset className="flex min-w-0 flex-col border-0 p-0">
      <legend className="mb-2 p-0 text-sm font-semibold">Cursos permitidos</legend>
      <div className="flex flex-wrap gap-2">
        {courses.map((course) => {
          const on = selected.includes(course.id)
          return (
            <button
              key={course.id}
              type="button"
              aria-pressed={on}
              onClick={() => toggle(course.id)}
              className={chipClass(on)}
            >
              {course.name}
            </button>
          )
        })}
      </div>
    </fieldset>
  )
}
