import { useId } from 'react'
import type { CourseDto } from '@/api/generated/types/CourseDto'
import { cn } from '@/lib/cn'
import { FieldError, inputClass } from './fields'

type DescriptionProps = React.ComponentProps<'textarea'> & { error: string | undefined }

export function DescriptionField({ error, ...textarea }: DescriptionProps) {
  const id = useId()
  return (
    <div className="flex flex-col gap-1.5">
      <label htmlFor={id} className="text-[13px] font-semibold">
        Descrição
      </label>
      <textarea id={id} rows={3} className={cn(inputClass, 'py-2.5 font-medium')} {...textarea} />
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
      <legend className="mb-2 p-0 text-[13px] font-semibold">Cursos permitidos</legend>
      <div className="flex flex-wrap gap-2">
        {courses.map((course) => {
          const on = selected.includes(course.id)
          return (
            <button
              key={course.id}
              type="button"
              aria-pressed={on}
              onClick={() => toggle(course.id)}
              className={cn(
                'min-h-11 max-w-full cursor-pointer wrap-anywhere border-2 border-foreground px-3 py-1 text-left text-xs font-semibold',
                on ? 'bg-primary text-primary-foreground' : 'bg-card text-foreground shadow-1',
              )}
            >
              {course.name}
            </button>
          )
        })}
      </div>
    </fieldset>
  )
}
