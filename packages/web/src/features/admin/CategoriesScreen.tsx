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
import { cardClass, EditActions, TextField } from './fields'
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
    <ul className="flex flex-col gap-4.5">
      {categories.map((category) => (
        <li key={category.id} className="border border-border bg-card px-3 py-2.5 shadow-1">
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
        <span className="min-w-0 flex-1 text-[17px] font-semibold break-words">{category.name}</span>
        <span className="border border-foreground px-1.5 py-0.5 font-mono text-xs break-all">
          {category.slug}
        </span>
      </div>
      <div className="mt-2 flex items-center gap-2">
        <p className="min-w-0 flex-1 font-mono text-xs wrap-anywhere text-muted-foreground">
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
    <form noValidate onSubmit={handleSubmit(save)} className="flex flex-col gap-2.5">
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
