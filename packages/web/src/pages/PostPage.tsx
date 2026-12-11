import { useRef, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { ResponseError } from '@/api/client'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { useGetPost } from '@/api/generated/hooks/useGetPost'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { AuthorLink } from '@/components/ui/AuthorLink'
import { Avatar } from '@/components/ui/Avatar'
import { Button, buttonVariants } from '@/components/ui/button'
import { ArrowLeftIcon } from '@/components/ui/icons'
import { Loading } from '@/components/ui/Loading'
import { Markdown } from '@/components/ui/Markdown'
import { QueryState } from '@/components/ui/QueryState'
import {
  CommentComposer,
  CommentItem,
  flatten,
  formatSize,
  placeholderOf,
  type ReplyTarget,
  uniqueById,
  useComments,
} from '@/features/comments'
import { OwnerMenu, PostEditor } from '@/features/edits'
import { categoryTone, commentsLabel } from '@/features/feed'
import { canRemoveContent, ModeratorMenu } from '@/features/moderation'
import { ReportButton } from '@/features/reports'
import { ThemeToggle } from '@/features/theme'
import { VoteBox } from '@/features/votes'
import { useNearEnd } from '@/hooks/useNearEnd'
import { cn } from '@/lib/cn'
import { relativeTime } from '@/lib/relativeTime'
import { NotFound } from './NotFound'

export function PostPage() {
  const { postId = '' } = useParams()
  const state = useLocation().state as { from?: string } | null
  const post = useGetPost({ path: { id: postId } })
  const me = useGetMe().data
  const categories = useListCategories().data ?? []
  const comments = useComments(postId)
  const [replyTo, setReplyTo] = useState<ReplyTarget | null>(null)
  const composerRef = useRef<HTMLTextAreaElement>(null)
  const canComment = post.data?.status === 'ACTIVE'
  const [editing, setEditing] = useState(false)
  const { hasNextPage, isFetchingNextPage, isFetchNextPageError, fetchNextPage } = comments
  const endRef = useNearEnd(() => {
    if (hasNextPage && !isFetchingNextPage && !isFetchNextPageError) void fetchNextPage()
  })

  if (ResponseError.is(post.error) && post.error.status === 404) return <NotFound />

  return (
    <>
      <title>Post · Fórum</title>
      <div className="flex flex-1 flex-col gap-5">
        <div className="sticky top-0 z-10 -mx-4 -mt-4 flex items-center gap-2.5 border-b border-border bg-card px-4 py-3 lg:static lg:m-0 lg:border-0 lg:bg-transparent lg:p-0">
          <Link
            to={{ pathname: '/', search: state?.from ?? '' }}
            aria-label="Voltar ao feed"
            className={cn(buttonVariants({ size: 'icon' }), 'no-underline')}
          >
            <ArrowLeftIcon />
          </Link>
          <h1 className="flex-1 text-[22px] font-semibold tracking-tight">Post</h1>
          <div className="lg:hidden">
            <ThemeToggle />
          </div>
          {post.data?.status === 'ACTIVE' && me && post.data.author?.id === me.id && (
            <OwnerMenu kind="post" id={post.data.id} onEdit={() => setEditing(true)} />
          )}
          {post.data &&
            me &&
            canRemoveContent(me, { status: post.data.status, authorId: post.data.author?.id }) && (
              <ModeratorMenu kind="post" id={post.data.id} />
            )}
        </div>

        <QueryState query={post}>
          {(data) => {
            const category = categories.find((c) => c.id === data.categoryId)
            const placeholder = placeholderOf(data.status)
            const nickname = data.author?.nickname
            return (
              <article className="flex flex-col border border-border bg-card shadow-2">
                <div
                  className={cn(
                    'flex items-center gap-2.5 border-b border-border px-3.5 py-3 text-cat-foreground',
                    category ? categoryTone(category.slug) : 'bg-cat-5',
                  )}
                >
                  <AuthorLink author={data.author} tabIndex={-1} aria-hidden="true">
                    <Avatar
                      nickname={nickname}
                      avatarUrl={data.author?.avatarUrl}
                      className="size-9 border border-cat-foreground bg-cat-surface text-base font-semibold"
                    />
                  </AuthorLink>
                  <div className="min-w-0 flex-1 leading-tight">
                    <div className="truncate font-mono text-sm font-bold">
                      <AuthorLink author={data.author}>@{nickname ?? 'usuário removido'}</AuthorLink>
                    </div>
                    <div className="font-mono text-xs">
                      {relativeTime(data.createdAt)}
                      {data.editedAt && ' · editado'}
                    </div>
                  </div>
                  {category && (
                    <span className="border border-cat-foreground bg-cat-surface px-2 py-0.5 font-mono text-xs font-bold tracking-wide uppercase">
                      {category.name}
                    </span>
                  )}
                </div>
                <div className="flex flex-col gap-3 px-3.5 py-4">
                  {placeholder ? (
                    <p className="font-mono text-[13px] font-bold text-muted-foreground line-through">
                      {placeholder}
                    </p>
                  ) : editing ? (
                    <PostEditor
                      id={data.id}
                      title={data.title ?? ''}
                      body={data.body ?? ''}
                      onDone={() => setEditing(false)}
                    />
                  ) : (
                    <>
                      <h2 className="text-[27px] leading-tight font-semibold tracking-tight">{data.title}</h2>
                      <div className="text-base leading-normal font-medium">
                        <Markdown>{data.body ?? ''}</Markdown>
                      </div>
                    </>
                  )}
                </div>
                {data.attachments.length > 0 && (
                  <ul className="flex flex-col gap-2 px-3.5 pb-3.5">
                    {data.attachments.map((file) => (
                      <li key={file.id}>
                        <a
                          href={file.url}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="inline-flex min-h-11 items-center gap-2 font-mono text-sm font-bold"
                        >
                          {file.fileName}{' '}
                          <span className="font-normal text-muted-foreground">({formatSize(file.size)})</span>
                        </a>
                      </li>
                    ))}
                  </ul>
                )}
                {(!placeholder || data.status === 'ACTIVE') && (
                  <div className="flex items-center px-3.5 pb-3.5">
                    {!placeholder && (
                      <VoteBox kind="post" id={data.id} score={data.score} myVote={data.myVote} />
                    )}
                    {data.status === 'ACTIVE' && !(me && data.author?.id === me.id) && (
                      <ReportButton
                        className="ml-auto"
                        target={{ kind: 'post', id: data.id, quote: data.title ?? '' }}
                        ariaLabel="Denunciar post"
                        label="Denunciar"
                      />
                    )}
                  </div>
                )}
              </article>
            )
          }}
        </QueryState>

        {post.data && (
          <section aria-labelledby="comments-heading" className="flex flex-col gap-4">
            <div className="flex items-center justify-between gap-2.5">
              <h2
                id="comments-heading"
                className="border-b-2 border-primary text-xl font-semibold tracking-tight"
              >
                {commentsLabel(post.data.commentCount)}
              </h2>
              <span className="font-mono text-xs font-bold tracking-wide uppercase">antigos primeiro</span>
            </div>
            <QueryState
              query={comments}
              isEmpty={(data) => data.pages.every((page) => page.items.length === 0)}
              emptyMessage="Sem comentários ainda. Seja o primeiro."
            >
              {(data) => (
                <>
                  <div className="flex flex-col gap-4">
                    {flatten(uniqueById(data.pages.flatMap((page) => page.items))).map((comment) => (
                      <CommentItem
                        key={comment.id}
                        comment={comment}
                        postAuthorId={post.data?.author?.id}
                        viewerId={me?.id}
                        viewerRoles={me?.roles}
                        onReply={
                          canComment
                            ? (target) => {
                                setReplyTo(target)
                                composerRef.current?.focus()
                              }
                            : undefined
                        }
                      />
                    ))}
                  </div>
                  {isFetchNextPageError && (
                    <div
                      role="alert"
                      className="flex flex-col gap-3 border border-border bg-card p-4 shadow-2"
                    >
                      <p>Não foi possível carregar mais comentários.</p>
                      <Button className="self-start" onClick={() => void fetchNextPage()}>
                        Tentar novamente
                      </Button>
                    </div>
                  )}
                  {isFetchingNextPage && <Loading />}
                  {hasNextPage && <div ref={endRef} aria-hidden="true" className="h-px" />}
                </>
              )}
            </QueryState>
          </section>
        )}

        {canComment && (
          <CommentComposer
            postId={postId}
            target={replyTo}
            onCancel={() => setReplyTo(null)}
            onSent={() => setReplyTo(null)}
            inputRef={composerRef}
          />
        )}
      </div>
    </>
  )
}
