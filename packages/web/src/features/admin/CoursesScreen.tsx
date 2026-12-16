import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useListCourses } from '@/api/generated/hooks/useListCourses'
import type { CourseDto } from '@/api/generated/types/CourseDto'
import { Button } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { AdminFrame } from './AdminFrame'
import { type CourseValues, courseResolver } from './courseForm'
import { useCourseRename, useNewCourse } from './courses'
import { EditActions, TextField } from './fields'
import { ListWithForm } from './ListWithForm'

export function CoursesScreen() {
  const courses = useListCourses()

  return (
    <AdminFrame title="Cursos" backTo="/admin">
      <ListWithForm
        list={
          <QueryState query={courses} isEmpty={(list) => list.length === 0} emptyMessage="Nenhum curso">
            {(list) => <CourseList courses={list} />}
          </QueryState>
        }
        form={<NewCourse />}
      />
    </AdminFrame>
  )
}

/** One card is edited at a time: opening another closes the one before, unsaved. */
function CourseList({ courses }: { courses: readonly CourseDto[] }) {
  const [editingId, setEditingId] = useState<string | null>(null)
  const close = () => setEditingId(null)

  return (
    <ul className={cn(boxClass, 'divide-y divide-border')}>
      {courses.map((course) => (
        <li key={course.id} className="px-4 py-3">
          {course.id === editingId ? (
            <RenameCourse course={course} onClose={close} />
          ) : (
            <div className="flex items-center gap-2">
              <span className="min-w-0 flex-1 text-sm font-semibold wrap-anywhere">{course.name}</span>
              <Button aria-label={`Editar ${course.name}`} onClick={() => setEditingId(course.id)}>
                Editar
              </Button>
            </div>
          )}
        </li>
      ))}
    </ul>
  )
}

function RenameCourse({ course, onClose }: { course: CourseDto; onClose: () => void }) {
  const { register, handleSubmit, formState } = useForm<CourseValues>({
    resolver: courseResolver,
    defaultValues: { name: course.name },
  })
  const rename = useCourseRename()
  const save = (values: CourseValues) =>
    rename.mutate({ path: { id: course.id }, body: values }, { onSuccess: onClose })

  return (
    <form noValidate onSubmit={handleSubmit(save)} className="flex flex-col gap-4">
      <TextField label="Nome do curso" error={formState.errors.name?.message} {...register('name')} />
      <EditActions pending={rename.isPending} onCancel={onClose} />
    </form>
  )
}

function NewCourse() {
  const { register, handleSubmit, reset, formState } = useForm<CourseValues>({
    resolver: courseResolver,
    defaultValues: { name: '' },
  })
  const creation = useNewCourse()
  const create = (values: CourseValues) => creation.mutate({ body: values }, { onSuccess: () => reset() })

  return (
    <form noValidate onSubmit={handleSubmit(create)} className={cn(boxClass, 'flex flex-col gap-4 p-4')}>
      <TextField label="Novo curso" error={formState.errors.name?.message} {...register('name')} />
      <Button type="submit" variant="primary" disabled={creation.isPending}>
        Criar curso
      </Button>
    </form>
  )
}
