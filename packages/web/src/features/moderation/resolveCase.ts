import { useQueryClient } from '@tanstack/react-query'
import { useResolveReportCase } from '@/api/generated/hooks/useResolveReportCase'
import { notify } from '@/lib/notify'
import { resolutionFailure } from './queueRules'

const QUEUE = [{ url: '/api/v1/moderation/reports' }]

/** Dismiss or remove the content of one case; both answers are a toast. */
export function useResolveCase(caseId: string) {
  const queryClient = useQueryClient()
  const resolution = useResolveReportCase({
    mutation: {
      onSuccess: () => {
        notify.success('Caso resolvido')
        return queryClient.invalidateQueries({ queryKey: QUEUE })
      },
      onError: (error) => {
        const failure = resolutionFailure(error)
        if (failure.refresh === 'now') void queryClient.invalidateQueries({ queryKey: QUEUE })
        if (failure.refresh === 'later') {
          void queryClient.invalidateQueries({ queryKey: QUEUE, refetchType: 'none' })
        }
        notify.error(failure.text)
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
