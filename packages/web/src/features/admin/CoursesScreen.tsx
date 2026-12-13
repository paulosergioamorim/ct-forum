import { useForm } from 'react-hook-form'
import { useListCourses } from '@/api/generated/hooks/useListCourses'
import { Button } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { cn } from '@/lib/cn'
import { AdminFrame } from './AdminFrame'
import { type CourseValues, courseResolver } from './courseForm'
import { useNewCourse } from './courses'
import { cardClass, TextField } from './fields'
import { ListWithForm } from './ListWithForm'

export function CoursesScreen() {
  const courses = useListCourses()

  return (
    <AdminFrame title="Cursos" backTo="/admin">
      <ListWithForm
        list={
          <QueryState query={courses} isEmpty={(list) => list.length === 0} emptyMessage="Nenhum curso">
            {(list) => (
              <ul className="flex flex-col gap-4.5">
                {list.map((course) => (
                  <li key={course.id} className="border border-border bg-card p-3 text-base font-semibold">
                    {course.name}
                  </li>
                ))}
              </ul>
            )}
          </QueryState>
        }
        form={<NewCourse />}
      />
    </AdminFrame>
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
    <form noValidate onSubmit={handleSubmit(create)} className={cn(cardClass, 'flex flex-col gap-2.5 p-3.5')}>
      <TextField label="Novo curso" error={formState.errors.name?.message} {...register('name')} />
      <Button type="submit" variant="primary" className="h-12" disabled={creation.isPending}>
        Criar curso
      </Button>
    </form>
  )
}
