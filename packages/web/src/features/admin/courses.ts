import { useQueryClient } from '@tanstack/react-query'
import { useCreateCourse } from '@/api/generated/hooks/useCreateCourse'
import { useUpdateCourse } from '@/api/generated/hooks/useUpdateCourse'
import { notify } from '@/lib/notify'
import { refusalSentence } from './refusals'

const COURSES = [{ url: '/api/v1/courses' }]

/** What a write of a course does when it is answered, also if its form is gone by then. */
function useAnswer(success: string) {
  const queryClient = useQueryClient()
  return {
    onSuccess: () => {
      notify.success(success)
      return queryClient.invalidateQueries({ queryKey: COURSES })
    },
    onError: (error: unknown) => notify.error(refusalSentence(error)),
  }
}

export function useNewCourse() {
  return useCreateCourse({ mutation: useAnswer('Curso criado') })
}

export function useCourseRename() {
  return useUpdateCourse({ mutation: useAnswer('Curso salvo') })
}
