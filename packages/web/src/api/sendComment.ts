import { useQueryClient } from '@tanstack/react-query'
import { useCreateComment } from '@/api/generated/hooks/useCreateComment'
import type { CommentResponse } from '@/api/generated/types/CommentResponse'
import { addComment, countComment } from '@/lib/commentCache'

// Keys as in `votes.ts`: the comment pages and the generated `getPost`.
const COMMENTS = [{ url: '/api/v1/posts/comments' }]
const postKey = (id: string) => [{ url: '/api/v1/posts/:id', params: { id } }]

type Callbacks = { onSuccess: () => void; onError: (error: unknown) => void }

/** `createComment`: the answer is added to the cached comment pages and counted in the cached post. */
export function useSendComment(postId: string) {
  const queryClient = useQueryClient()
  const mutation = useCreateComment({
    mutation: {
      onSuccess: (comment: CommentResponse) => {
        queryClient.setQueriesData(
          { queryKey: [...COMMENTS, postId] },
          (data: Parameters<typeof addComment>[0]) => addComment(data, comment, comment.parentId),
        )
        queryClient.setQueryData(postKey(postId), countComment)
      },
    },
  })
  return {
    pending: mutation.isPending,
    send: (body: string, parentId: string | null, callbacks: Callbacks) =>
      mutation.mutate({ path: { postId }, body: parentId ? { body, parentId } : { body } }, callbacks),
  }
}
