import type { CourseDto } from '@/api/generated/types/CourseDto'

const MONTHS = [
  'janeiro',
  'fevereiro',
  'março',
  'abril',
  'maio',
  'junho',
  'julho',
  'agosto',
  'setembro',
  'outubro',
  'novembro',
  'dezembro',
]

/** "Entrou em dezembro de 2026". */
export function joinedLabel(createdAt: string): string {
  const date = new Date(createdAt)
  return `Entrou em ${MONTHS[date.getUTCMonth()]} de ${date.getUTCFullYear()}`
}

/** The name of the course, or null when the user has none or the course is not in the list. */
export function courseNameOf(courses: readonly CourseDto[], courseId: string | null): string | null {
  return courses.find((course) => course.id === courseId)?.name ?? null
}

/** Whether the owner of a profile is asked to fill it: only on their own, and only while `about` or `bio` is empty. */
export function invitesToFill(user: { about: string | null; bio: string | null }, isMine: boolean): boolean {
  return isMine && (!user.about || !user.bio)
}
