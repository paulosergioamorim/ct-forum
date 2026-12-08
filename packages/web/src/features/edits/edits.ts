import { useQueryClient } from '@tanstack/react-query'
import { useDeleteComment } from '@/api/generated/hooks/useDeleteComment'
import { useDeletePost } from '@/api/generated/hooks/useDeletePost'
import { useUpdateComment } from '@/api/generated/hooks/useUpdateComment'
import { useUpdatePost } from '@/api/generated/hooks/useUpdatePost'
import { notify } from '@/lib/notify'
import {
  applyCommentDeleted,
  applyCommentEdit,
  applyPostEdit,
  applyPostEditToPages,
  type CommentPatch,
  type PostPatch,
} from './editCache'
import { editFailure } from './editRules'

// The cache keys of `feed.ts`, `comments.ts` and the generated `getPost` (spelled here as in `votes.ts`).
const FEED = [{ url: '/api/v1/posts' }, 'feed']
const COMMENTS = [{ url: '/api/v1/posts/comments' }]
const postKey = (id: string) => [{ url: '/api/v1/posts/:id', params: { id } }]

/**
 * Edit and delete of one post or comment of the viewer. Each answer updates every cached copy and says
 * so in a toast; a refusal is a toast with its text, and a 409 `content_removed` also reloads the item
 * to its removed state.
 */
export function useEdits(kind: 'post' | 'comment', id: string) {
  const queryClient = useQueryClient()

  const refused = (error: unknown) => {
    const failure = editFailure(error)
    if (failure.removed) {
      void queryClient.invalidateQueries({ queryKey: kind === 'post' ? FEED : COMMENTS })
      if (kind === 'post') void queryClient.invalidateQueries({ queryKey: postKey(id) })
    }
    notify.error(failure.text)
  }

  const updatePost = useUpdatePost({
    mutation: {
      onSuccess: (post) => {
        const patch: PostPatch = { title: post.title, body: post.body, editedAt: post.editedAt }
        queryClient.setQueriesData({ queryKey: FEED }, (data: Parameters<typeof applyPostEditToPages>[0]) =>
          applyPostEditToPages(data, id, patch),
        )
        // the feed's `preview` comes from the body: refetch it the next time the feed is shown
        void queryClient.invalidateQueries({ queryKey: FEED, refetchType: 'none' })
        queryClient.setQueryData(postKey(id), (data: Parameters<typeof applyPostEdit>[0]) =>
          applyPostEdit(data, patch),
        )
        notify.success('Post editado')
      },
      onError: refused,
    },
  })
  const updateComment = useUpdateComment({
    mutation: {
      onSuccess: (comment) => {
        const patch: CommentPatch = { body: comment.body, editedAt: comment.editedAt }
        queryClient.setQueriesData({ queryKey: COMMENTS }, (data: Parameters<typeof applyCommentEdit>[0]) =>
          applyCommentEdit(data, id, patch),
        )
        notify.success('Comentário editado')
      },
      onError: refused,
    },
  })
  const deletePost = useDeletePost({ mutation: { onError: refused } })
  const deleteComment = useDeleteComment({ mutation: { onError: refused } })

  return {
    pending:
      updatePost.isPending || updateComment.isPending || deletePost.isPending || deleteComment.isPending,
    savePost: (changes: { title?: string; body?: string }, onSaved: () => void) =>
      updatePost.mutate({ path: { id }, body: changes }, { onSuccess: onSaved }),
    saveComment: (body: string, onSaved: () => void) =>
      updateComment.mutate({ path: { id }, body: { body } }, { onSuccess: onSaved }),
    /** Delete the post or comment; `onDeleted` runs once the cache is updated. */
    remove: (onDeleted: () => void) => {
      const done = () => {
        if (kind === 'post') {
          void queryClient.invalidateQueries({ queryKey: FEED })
        } else {
          queryClient.setQueriesData(
            { queryKey: COMMENTS },
            (data: Parameters<typeof applyCommentDeleted>[0]) => applyCommentDeleted(data, id),
          )
        }
        notify.success(kind === 'post' ? 'Post apagado' : 'Comentário apagado')
        onDeleted()
      }
      if (kind === 'post') deletePost.mutate({ path: { id } }, { onSuccess: done })
      else deleteComment.mutate({ path: { id } }, { onSuccess: done })
    },
  }
}
