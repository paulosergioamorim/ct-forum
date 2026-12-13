import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { cancelAccountDeletion } from '@/api/generated/clients/cancelAccountDeletion'
import { getAccountDeletion } from '@/api/generated/clients/getAccountDeletion'
import { requestAccountDeletion } from '@/api/generated/clients/requestAccountDeletion'
import { getAccountDeletionQueryKey } from '@/api/generated/hooks/useGetAccountDeletion'
import type { CreateDeletionRequest } from '@/api/generated/types/CreateDeletionRequest'
import type { DeletionResponse } from '@/api/generated/types/DeletionResponse'
import { notify } from '@/lib/notify'
import { toProblem } from '@/lib/problem'
import { deletionRefusal, isNotRequested } from './deletionRules'

const key = getAccountDeletionQueryKey()

/**
 * The pending request of the user, `null` when there is none. Not the generated hook: "none" is a 404
 * there, and a query in error goes back to loading on every refetch, which would empty the form.
 */
export function useAccountDeletion() {
  return useQuery({
    queryKey: key,
    queryFn: async (): Promise<DeletionResponse | null> => {
      try {
        return await getAccountDeletion().unwrap()
      } catch (error) {
        if (isNotRequested(error)) return null
        throw error
      }
    },
  })
}

/** A refusal means the screen is behind the API: it says why and reads the state again. */
function useRefusal() {
  const queryClient = useQueryClient()
  return (error: unknown) => {
    notify.error(deletionRefusal(error))
    return queryClient.invalidateQueries({ queryKey: key })
  }
}

/** `onMismatch` runs instead of the toast: that sentence belongs under the nickname input (AD-082). */
export function useRequestDeletion(onMismatch: () => void) {
  const queryClient = useQueryClient()
  const refused = useRefusal()
  return useMutation({
    mutationFn: (body: CreateDeletionRequest) => requestAccountDeletion({ body }).unwrap(),
    onSuccess: (deletion) => {
      queryClient.setQueryData(key, deletion)
      notify.success('Exclusão agendada.')
    },
    onError: (error) => {
      if (toProblem(error).code === 'nickname_mismatch') return onMismatch()
      return refused(error)
    },
  })
}

export function useCancelDeletion() {
  const queryClient = useQueryClient()
  const refused = useRefusal()
  return useMutation({
    mutationFn: () => cancelAccountDeletion().unwrap(),
    onSuccess: () => {
      queryClient.setQueryData(key, null)
      notify.success('Exclusão cancelada.')
    },
    onError: refused,
  })
}
