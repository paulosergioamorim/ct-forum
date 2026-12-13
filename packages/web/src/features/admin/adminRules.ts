import type { CourseDto } from '@/api/generated/types/CourseDto'
import { relativeTime } from '@/lib/relativeTime'

const list = new Intl.ListFormat('pt-BR', { type: 'conjunction' })

/** Who may contribute to a category, the courses named in the order of the course list. */
export function accessText(allowedCourseIds: readonly string[], courses: readonly CourseDto[]): string {
  if (allowedCourseIds.length === 0) return 'Aberta a todos os cursos'
  const allowed = courses.filter((course) => allowedCourseIds.includes(course.id))
  const names = allowed.map((course) => course.name)
  return `Só ${list.format(names)}`
}

const OVERDUE_AFTER_MS = 72 * 60 * 60 * 1000

/** The band of a pending deletion: how long it waits, and whether that is too long (three full days). */
export function waitingBand(erasedAt: string, now: number = Date.now()) {
  const waited = now - new Date(erasedAt).getTime()
  return { text: `apagada na API ${relativeTime(erasedAt, now)}`, overdue: waited >= OVERDUE_AFTER_MS }
}

const MONTHS = ['jan', 'fev', 'mar', 'abr', 'mai', 'jun', 'jul', 'ago', 'set', 'out', 'nov', 'dez']
const twoDigits = (value: number) => String(value).padStart(2, '0')

/** "2 dez 2026, 09:14", in the time of who reads. */
export function localDateTime(iso: string): string {
  const date = new Date(iso)
  const day = `${date.getDate()} ${MONTHS[date.getMonth()]} ${date.getFullYear()}`
  const time = `${twoDigits(date.getHours())}:${twoDigits(date.getMinutes())}`
  return `${day}, ${time}`
}
