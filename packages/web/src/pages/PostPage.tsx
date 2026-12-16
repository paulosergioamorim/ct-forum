import { useRef, useState } from 'react'
import { Link, useLocation, useParams } from 'react-router'
import { ResponseError } from '@/api/client'
import { useGetMe } from '@/api/generated/hooks/useGetMe'
import { useGetPost } from '@/api/generated/hooks/useGetPost'
import { useListCategories } from '@/api/generated/hooks/useListCategories'
import { AuthorLink } from '@/components/ui/AuthorLink'
import { Avatar } from '@/components/ui/Avatar'
import { Button, buttonVariants } from '@/components/ui/button'
import { CategoryLabel } from '@/components/ui/CategoryLabel'
import { EnterItem } from '@/components/ui/EnterItem'
import { ImagePreview } from '@/components/ui/ImagePreview'
import { ArrowLeftIcon, PaperclipIcon } from '@/components/ui/icons'
import { Loading } from '@/components/ui/Loading'
import { Markdown } from '@/components/ui/Markdown'
import { QueryState } from '@/components/ui/QueryState'
import { boxClass, pageBarClass, pageTitleClass } from '@/components/ui/styles'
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
import { firstPageOf } from '@/lib/firstPage'
import { isPreviewable } from '@/lib/previewable'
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
        <div className={pageBarClass}>
          <Link
            to={{ pathname: '/', search: state?.from ?? '' }}
            aria-label="Voltar ao feed"
            className={cn(buttonVariants({ size: 'icon' }), 'no-underline')}
          >
            <ArrowLeftIcon />
          </Link>
          <h1 className={pageTitleClass}>Post</h1>
          <div className="md:hidden">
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
              <article className={boxClass}>
                <div className="flex flex-wrap items-center gap-x-2 gap-y-1 rounded-t-[5px] border-b border-border bg-muted px-4 py-3 text-[13px]">
                  <AuthorLink author={data.author} tabIndex={-1} aria-hidden="true">
                    <Avatar
                      nickname={nickname}
                      avatarUrl={data.author?.avatarUrl}
                      className="size-8 text-sm"
                    />
                  </AuthorLink>
                  <AuthorLink author={data.author} className="truncate font-semibold">
                    @{nickname ?? 'usuário removido'}
                  </AuthorLink>
                  <span className="text-muted-foreground">
                    {relativeTime(data.createdAt)}
                    {data.editedAt && ' · editado'}
                  </span>
                  {category && <CategoryLabel name={category.name} tone={categoryTone(category.slug)} />}
                </div>
                <div className="flex flex-col gap-3 p-4">
                  {placeholder ? (
                    <p className="text-sm text-muted-foreground italic">{placeholder}</p>
                  ) : editing ? (
                    <PostEditor
                      id={data.id}
                      title={data.title ?? ''}
                      body={data.body ?? ''}
                      onDone={() => setEditing(false)}
                    />
                  ) : (
                    <>
                      <h2 className="text-2xl leading-tight font-semibold text-pretty wrap-anywhere">
                        {data.title}
                      </h2>
                      <div className="max-w-[75ch] text-[15px]">
                        <Markdown>{data.body ?? ''}</Markdown>
                      </div>
                    </>
                  )}
                </div>
                {data.attachments.length > 0 && (
                  <ul className="flex flex-row flex-wrap items-stretch gap-2 px-4 pb-3">
                    {data.attachments.map((file) => (
                      <li key={file.id} className={isPreviewable(file.contentType) ? 'max-w-full' : 'w-full'}>
                        {isPreviewable(file.contentType) ? (
                          <ImagePreview
                            fileName={file.fileName}
                            sizeLabel={formatSize(file.size)}
                            url={file.url}
                            altText={file.altText}
                          />
                        ) : (
                          <a
                            href={file.url}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="inline-flex min-h-11 max-w-full items-center gap-2 text-sm font-medium wrap-anywhere text-accent underline-offset-2 hover:underline dense:min-h-8"
                          >
                            <PaperclipIcon />
                            {file.fileName}{' '}
                            <span className="font-normal text-muted-foreground">
                              ({formatSize(file.size)})
                            </span>
                          </a>
                        )}
                      </li>
                    ))}
                  </ul>
                )}
                {(!placeholder || data.status === 'ACTIVE') && (
                  <div className="flex items-center px-4 pb-4">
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
              <h2 id="comments-heading" className="text-base font-semibold">
                {commentsLabel(post.data.commentCount)}
              </h2>
              <span className="text-[13px] text-muted-foreground">antigos primeiro</span>
            </div>
            <QueryState
              query={firstPageOf(comments)}
              isEmpty={(data) => data.pages.every((page) => page.items.length === 0)}
              emptyMessage="Sem comentários ainda. Seja o primeiro."
            >
              {(data) => (
                <>
                  <div className="flex flex-col gap-4">
                    {flatten(uniqueById(data.pages.flatMap((page) => page.items))).map((comment) => (
                      <EnterItem key={comment.id}>
                        <CommentItem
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
                      </EnterItem>
                    ))}
                  </div>
                  {isFetchNextPageError && (
                    <div role="alert" className={cn(boxClass, 'flex flex-col gap-3 p-4 text-sm')}>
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
