import { useQueryClient } from '@tanstack/react-query'
import { useCreateCategory } from '@/api/generated/hooks/useCreateCategory'
import { useUpdateCategory } from '@/api/generated/hooks/useUpdateCategory'
import { notify } from '@/lib/notify'
import { refusalSentence } from './refusals'

const CATEGORIES = [{ url: '/api/v1/categories' }]

/** What a write of a category does when it is answered, also if its form is gone by then. */
function useAnswer(success: string) {
  const queryClient = useQueryClient()
  return {
    onSuccess: () => {
      notify.success(success)
      return queryClient.invalidateQueries({ queryKey: CATEGORIES })
    },
    onError: (error: unknown) => notify.error(refusalSentence(error)),
  }
}

export function useNewCategory() {
  return useCreateCategory({ mutation: useAnswer('Categoria criada') })
}

export function useCategorySave() {
  return useUpdateCategory({ mutation: useAnswer('Categoria salva') })
}
