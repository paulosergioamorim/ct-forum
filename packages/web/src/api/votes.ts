import { useQueryClient } from '@tanstack/react-query'
import { useRemoveCommentVote } from '@/api/generated/hooks/useRemoveCommentVote'
import { useRemovePostVote } from '@/api/generated/hooks/useRemovePostVote'
import { useVoteComment } from '@/api/generated/hooks/useVoteComment'
import { useVotePost } from '@/api/generated/hooks/useVotePost'
import { applyVoteToPages, applyVoteToTree, type Voted } from '@/lib/voteCache'

export type VoteKind = 'post' | 'comment'

// The cache keys of `feed.ts`, `comments.ts` and the generated `getPost` (its key is spelled here so that
// the module does not import the hook, which the screens' tests replace).
const FEED = [{ url: '/api/v1/posts' }, 'feed']
const COMMENTS = [{ url: '/api/v1/posts/comments' }]
const postKey = (id: string) => [{ url: '/api/v1/posts/:id', params: { id } }]

/**
 * The vote of one post or comment: `send` makes the call, the answer replaces `score` and `myVote` in every
 * cached copy of the item (Feed pages, Post, comment tree), and a refusal goes to `onRefused`.
 */
export function useVote(kind: VoteKind, id: string, onRefused: (error: unknown) => void, onDone: () => void) {
  const queryClient = useQueryClient()

  const done = (vote: Voted) => {
    if (kind === 'post') {
      queryClient.setQueriesData({ queryKey: FEED }, (data: Parameters<typeof applyVoteToPages>[0]) =>
        applyVoteToPages(data, id, vote),
      )
      queryClient.setQueryData(postKey(id), (post: Voted | undefined) => (post ? { ...post, ...vote } : post))
    } else {
      queryClient.setQueriesData({ queryKey: COMMENTS }, (data: Parameters<typeof applyVoteToTree>[0]) =>
        applyVoteToTree(data, id, vote),
      )
    }
    onDone()
  }
  const options = { mutation: { onSuccess: done, onError: onRefused } }

  const putPost = useVotePost(options)
  const deletePost = useRemovePostVote(options)
  const putComment = useVoteComment(options)
  const deleteComment = useRemoveCommentVote(options)

  const put = kind === 'post' ? putPost : putComment
  const remove = kind === 'post' ? deletePost : deleteComment
  return {
    pending: put.isPending || remove.isPending,
    put: (value: 1 | -1) => put.mutate({ path: { id }, body: { value } }),
    remove: () => remove.mutate({ path: { id } }),
    /** Reload the item (and the lists it is in) after a 409 `content_removed`. */
    reload: () => {
      void queryClient.invalidateQueries({ queryKey: kind === 'post' ? FEED : COMMENTS })
      if (kind === 'post') void queryClient.invalidateQueries({ queryKey: postKey(id) })
    },
  }
}
