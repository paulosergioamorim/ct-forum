import { useQueryClient } from '@tanstack/react-query'
import { useResolveReportCase } from '@/api/generated/hooks/useResolveReportCase'
import { resolutionFailure } from './queueRules'

const QUEUE = [{ url: '/api/v1/moderation/reports' }]

/** Dismiss or remove the content of one case; a refusal goes to `onRefused` with its sentence. */
export function useResolveCase(caseId: string, onRefused: (text: string) => void) {
  const queryClient = useQueryClient()
  const resolution = useResolveReportCase({
    mutation: {
      onSuccess: () => queryClient.invalidateQueries({ queryKey: QUEUE }),
      onError: (error) => {
        const failure = resolutionFailure(error)
        if (failure.refresh === 'now') void queryClient.invalidateQueries({ queryKey: QUEUE })
        if (failure.refresh === 'later') {
          void queryClient.invalidateQueries({ queryKey: QUEUE, refetchType: 'none' })
        }
        onRefused(failure.text)
      },
    },
  })

  return {
    pending: resolution.isPending,
    dismiss: () => resolution.mutate({ path: { id: caseId }, body: { outcome: 'DISMISSED' } }),
    removeContent: (reason: string) =>
      resolution.mutate({ path: { id: caseId }, body: { outcome: 'ACTIONED', reason } }),
  }
}
