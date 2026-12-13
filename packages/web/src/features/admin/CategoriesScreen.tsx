import { useForm } from 'react-hook-form'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { useListCourses } from '@/api/generated/hooks/useListCourses'
import type { CategoryResponse } from '@/api/generated/types/CategoryResponse'
import type { CourseDto } from '@/api/generated/types/CourseDto'
import type { CreateCategoryRequest } from '@/api/generated/types/CreateCategoryRequest'
import { Button } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { cn } from '@/lib/cn'
import { AdminFrame } from './AdminFrame'
import { accessText } from './adminRules'
import { CourseChips, DescriptionField } from './CategoryFields'
import { useNewCategory } from './categories'
import { type NewCategoryValues, nameLimits, newCategoryResolver } from './categoryForm'
import { cardClass, TextField } from './fields'
import { ListWithForm } from './ListWithForm'

export function CategoriesScreen() {
  const categories = useListCategories()
  const courses = useListCourses()

  return (
    <AdminFrame title="Categorias" backTo="/admin">
      <QueryState query={courses}>
        {(courseList) => (
          <ListWithForm
            list={
              <QueryState
                query={categories}
                isEmpty={(list) => list.length === 0}
                emptyMessage="Nenhuma categoria"
              >
                {(list) => <CategoryList categories={list} courses={courseList} />}
              </QueryState>
            }
            form={<NewCategory courses={courseList} />}
          />
        )}
      </QueryState>
    </AdminFrame>
  )
}

type ListProps = { categories: readonly CategoryResponse[]; courses: readonly CourseDto[] }

function CategoryList({ categories, courses }: ListProps) {
  return (
    <ul className="flex flex-col gap-4.5">
      {categories.map((category) => (
        <li key={category.id} className="border border-border bg-card px-3 py-2.5 shadow-1">
          <div className="flex items-center gap-2">
            <span className="min-w-0 flex-1 text-[17px] font-semibold break-words">{category.name}</span>
            <span className="border border-foreground px-1.5 py-0.5 font-mono text-xs break-all">
              {category.slug}
            </span>
          </div>
          <p className="mt-2 font-mono text-xs text-muted-foreground">
            {accessText(category.allowedCourseIds, courses)}
          </p>
        </li>
      ))}
    </ul>
  )
}

const EMPTY: NewCategoryValues = { name: '', slug: '', description: '', allowedCourseIds: [] }

function NewCategory({ courses }: { courses: readonly CourseDto[] }) {
  const { register, handleSubmit, reset, setValue, watch, formState } = useForm<
    NewCategoryValues,
    unknown,
    CreateCategoryRequest
  >({
    resolver: newCategoryResolver,
    defaultValues: EMPTY,
  })
  const { errors } = formState
  const creation = useNewCategory()
  const create = (body: CreateCategoryRequest) => creation.mutate({ body }, { onSuccess: () => reset() })

  return (
    <form noValidate onSubmit={handleSubmit(create)} className={cn(cardClass, 'flex flex-col gap-2.5 p-3.5')}>
      <h2 className="font-mono text-[13px] font-bold">Nova categoria</h2>
      <TextField
        label={`Nome (${nameLimits.min} a ${nameLimits.max})`}
        error={errors.name?.message}
        {...register('name')}
      />
      <TextField label="Slug (minúsculas e hífens)" error={errors.slug?.message} {...register('slug')} />
      <DescriptionField error={errors.description?.message} {...register('description')} />
      <CourseChips
        courses={courses}
        selected={watch('allowedCourseIds') ?? []}
        onChange={(selected) => setValue('allowedCourseIds', selected)}
      />
      <Button type="submit" variant="primary" className="h-12" disabled={creation.isPending}>
        Criar categoria
      </Button>
    </form>
  )
}
