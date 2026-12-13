import { useQueryClient } from '@tanstack/react-query'
import { useConfirmIdentityDeletion } from '@/api/generated/hooks/useConfirmIdentityDeletion'
import { notify } from '@/lib/notify'
import { refusalSentence } from './refusals'

const DELETIONS = [{ url: '/api/v1/admin/account-deletions' }]

/** Confirms that the user was deleted in Keycloak. Either answer reads the pending list again. */
export function useDeletionConfirmation() {
  const queryClient = useQueryClient()
  const reload = () => queryClient.invalidateQueries({ queryKey: DELETIONS })
  return useConfirmIdentityDeletion({
    mutation: {
      onSuccess: () => {
        notify.success('Confirmado. Em 24 horas a API apaga o que restar e encerra o registro.')
        return reload()
      },
      onError: (error) => {
        notify.error(refusalSentence(error))
        return reload()
      },
    },
  })
}
