import { useIsMutating, useQueryClient } from '@tanstack/react-query'
import {
  getEmailPreferencesQueryKey,
  getEmailPreferencesQueryOptions,
  useGetEmailPreferences,
} from '@/api/generated/hooks/useGetEmailPreferences'
import {
  updateEmailPreferencesMutationKey,
  useUpdateEmailPreferences,
} from '@/api/generated/hooks/useUpdateEmailPreferences'
import {
  updateEmailTypePreferenceMutationKey,
  useUpdateEmailTypePreference,
} from '@/api/generated/hooks/useUpdateEmailTypePreference'
import type { EmailPreferencesResponse } from '@/api/generated/types/EmailPreferencesResponse'
import { notify } from '@/lib/notify'
import { type EmailType, SAVE_FAILED_MESSAGE, SAVED_MESSAGE, withGlobal, withType } from './emailRules'

export const emailPreferencesQueryOptions = getEmailPreferencesQueryOptions

export const useEmailPreferences = useGetEmailPreferences

/** Shows the new value at once; a failed save puts back only this switch, so a change made meanwhile to another stays. */
function useCachedPreferences() {
  const queryClient = useQueryClient()
  const key = getEmailPreferencesQueryKey()
  return (change: (current: EmailPreferencesResponse) => EmailPreferencesResponse) =>
    queryClient.setQueryData<EmailPreferencesResponse>(key, (current) => current && change(current))
}

/** The global switch: `set(enabled)` saves it, and `pending` is true until the answer. */
export function useGlobalEmailSwitch() {
  const show = useCachedPreferences()
  const update = useUpdateEmailPreferences({
    mutation: {
      onMutate: ({ body }) => show((current) => withGlobal(current, body.enabled)),
      onSuccess: () => notify.success(SAVED_MESSAGE),
      onError: (_error, { body }) => {
        show((current) => withGlobal(current, !body.enabled))
        notify.error(SAVE_FAILED_MESSAGE)
      },
    },
  })
  const pending = useIsMutating({ mutationKey: updateEmailPreferencesMutationKey() }) > 0
  return { pending, set: (enabled: boolean) => update.mutate({ body: { enabled } }) }
}

/** One type switch: `set(enabled)` saves it, and `pending` is true until the answer, for this type only. */
export function useTypeEmailSwitch(type: EmailType) {
  const show = useCachedPreferences()
  const update = useUpdateEmailTypePreference({
    mutation: {
      onMutate: ({ path, body }) =>
        show((current) => withType(current, path.type as EmailType, body.enabled)),
      onSuccess: () => notify.success(SAVED_MESSAGE),
      onError: (_error, { path, body }) => {
        show((current) => withType(current, path.type as EmailType, !body.enabled))
        notify.error(SAVE_FAILED_MESSAGE)
      },
    },
  })
  const pending =
    useIsMutating({
      mutationKey: updateEmailTypePreferenceMutationKey(),
      predicate: (mutation) => (mutation.state.variables as { path: { type: string } }).path.type === type,
    }) > 0
  return { pending, set: (enabled: boolean) => update.mutate({ path: { type }, body: { enabled } }) }
}
