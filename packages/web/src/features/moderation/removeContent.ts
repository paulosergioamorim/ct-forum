import { useQueryClient } from '@tanstack/react-query'
import { useRemoveComment } from '@/api/generated/hooks/useRemoveComment'
import { useRemovePost } from '@/api/generated/hooks/useRemovePost'
import { notify } from '@/lib/notify'
import { removalFailure } from './queueRules'

// The cache keys of `feed.ts`, `comments.ts` and the generated `getPost` (spelled here as in `edits.ts`).
const FEED = [{ url: '/api/v1/posts' }, 'feed']
const COMMENTS = [{ url: '/api/v1/posts/comments' }]
const postKey = (id: string) => [{ url: '/api/v1/posts/:id', params: { id } }]

/** The direct removal of one post or comment by a moderator; both answers are a toast. */
export function useRemoveContent(kind: 'post' | 'comment', id: string) {
  const queryClient = useQueryClient()
  const reload = () => {
    void queryClient.invalidateQueries({ queryKey: kind === 'post' ? postKey(id) : COMMENTS })
    if (kind === 'post') void queryClient.invalidateQueries({ queryKey: FEED })
  }
  const options = {
    mutation: {
      onError: (error: unknown) => {
        const failure = removalFailure(error)
        if (failure.refresh) reload()
        notify.error(failure.text)
      },
    },
  }
  const removePost = useRemovePost(options)
  const removeComment = useRemoveComment(options)

  return {
    pending: removePost.isPending || removeComment.isPending,
    remove: (reason: string, onRemoved: () => void) => {
      const done = () => {
        reload()
        notify.success(kind === 'post' ? 'Post removido' : 'Comentário removido')
        onRemoved()
      }
      if (kind === 'post') removePost.mutate({ path: { id }, body: { reason } }, { onSuccess: done })
      else removeComment.mutate({ path: { id }, body: { reason } }, { onSuccess: done })
    },
  }
}
