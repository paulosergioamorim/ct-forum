import { useState } from 'react'
import { useForm } from 'react-hook-form'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { useListCourses } from '@/api/generated/hooks/useListCourses'
import type { CategoryResponse } from '@/api/generated/types/CategoryResponse'
import type { CourseDto } from '@/api/generated/types/CourseDto'
import type { CreateCategoryRequest } from '@/api/generated/types/CreateCategoryRequest'
import type { UpdateCategoryRequest } from '@/api/generated/types/UpdateCategoryRequest'
import { Button } from '@/components/ui/button'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass } from '@/components/ui/styles'
import { cn } from '@/lib/cn'
import { AdminFrame } from './AdminFrame'
import { accessText } from './adminRules'
import { CourseChips, DescriptionField } from './CategoryFields'
import { useCategorySave, useNewCategory } from './categories'
import {
  type CategoryValues,
  categoryResolver,
  type NewCategoryValues,
  nameLimits,
  newCategoryResolver,
  valuesOf,
} from './categoryForm'
import { EditActions, TextField } from './fields'
import { ListWithForm } from './ListWithForm'

export function CategoriesScreen() {
  const categories = useListCategories()
  const courses = useListCourses()
  // a failed re-read keeps the courses already read, so the form keeps what was typed
  const coursesRead = { ...courses, error: courses.data ? null : courses.error }

  return (
    <AdminFrame title="Categorias" backTo="/admin">
      <QueryState query={coursesRead}>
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

/** One card is edited at a time: opening another closes the one before, unsaved. */
function CategoryList({ categories, courses }: ListProps) {
  const [editingId, setEditingId] = useState<string | null>(null)
  const close = () => setEditingId(null)

  return (
    <ul className={cn(boxClass, 'divide-y divide-border')}>
      {categories.map((category) => (
        <li key={category.id} className="p-4">
          {category.id === editingId ? (
            <EditCategory category={category} courses={courses} onClose={close} />
          ) : (
            <CategorySummary category={category} courses={courses} onEdit={() => setEditingId(category.id)} />
          )}
        </li>
      ))}
    </ul>
  )
}

type SummaryProps = { category: CategoryResponse; courses: readonly CourseDto[]; onEdit: () => void }

function CategorySummary({ category, courses, onEdit }: SummaryProps) {
  return (
    <>
      <div className="flex items-center gap-2">
        <span className="min-w-0 flex-1 text-sm font-semibold break-words">{category.name}</span>
        <span className="rounded-md bg-muted px-1.5 py-0.5 font-mono text-xs break-all text-muted-foreground">
          {category.slug}
        </span>
      </div>
      <div className="mt-2 flex items-center gap-2">
        <p className="min-w-0 flex-1 text-[13px] wrap-anywhere text-muted-foreground">
          {accessText(category.allowedCourseIds, courses)}
        </p>
        <Button aria-label={`Editar ${category.name}`} onClick={onEdit}>
          Editar
        </Button>
      </div>
    </>
  )
}

type EditProps = { category: CategoryResponse; courses: readonly CourseDto[]; onClose: () => void }

function EditCategory({ category, courses, onClose }: EditProps) {
  const { register, handleSubmit, setValue, watch, formState } = useForm<
    CategoryValues,
    unknown,
    UpdateCategoryRequest
  >({
    resolver: categoryResolver,
    defaultValues: valuesOf(category),
  })
  const { errors } = formState
  const update = useCategorySave()
  const save = (body: UpdateCategoryRequest) =>
    update.mutate({ path: { id: category.id }, body }, { onSuccess: onClose })

  return (
    <form noValidate onSubmit={handleSubmit(save)} className="flex flex-col gap-4">
      <TextField
        label={`Nome (${nameLimits.min} a ${nameLimits.max})`}
        error={errors.name?.message}
        {...register('name')}
      />
      <TextField
        label="Slug (não muda)"
        error={undefined}
        value={category.slug}
        readOnly
        className="border-dashed"
      />
      <DescriptionField error={errors.description?.message} {...register('description')} />
      <CourseChips
        courses={courses}
        selected={watch('allowedCourseIds') ?? []}
        onChange={(selected) => setValue('allowedCourseIds', selected)}
      />
      <EditActions pending={update.isPending} onCancel={onClose} />
    </form>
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
    <form noValidate onSubmit={handleSubmit(create)} className={cn(boxClass, 'flex flex-col gap-4 p-4')}>
      <h2 className="text-base font-semibold">Nova categoria</h2>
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
      <Button type="submit" variant="primary" disabled={creation.isPending}>
        Criar categoria
      </Button>
    </form>
  )
}
