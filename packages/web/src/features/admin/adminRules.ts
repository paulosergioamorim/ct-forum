import type { CourseDto } from '@/api/generated/types/CourseDto'

const list = new Intl.ListFormat('pt-BR', { type: 'conjunction' })

/** Who may contribute to a category, the courses named in the order of the course list. */
export function accessText(allowedCourseIds: readonly string[], courses: readonly CourseDto[]): string {
  if (allowedCourseIds.length === 0) return 'Aberta a todos os cursos'
  const allowed = courses.filter((course) => allowedCourseIds.includes(course.id))
  const names = allowed.map((course) => course.name)
  return `Só ${list.format(names)}`
}
