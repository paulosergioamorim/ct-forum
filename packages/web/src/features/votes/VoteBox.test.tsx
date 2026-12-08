import { QueryClient, QueryClientProvider, useQuery } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { VoteBox } from './VoteBox'

const calls = vi.hoisted(() => ({
  votePost: vi.fn(),
  removePost: vi.fn(),
  voteComment: vi.fn(),
  removeComment: vi.fn(),
}))

const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))

// the generated hooks, with the real `useMutation` under them and the client call replaced
vi.mock('@/api/generated/hooks/useVotePost', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useVotePost: (o: never) =>
      useMutation({ mutationFn: calls.votePost, ...(o as { mutation: object }).mutation }),
  }
})
vi.mock('@/api/generated/hooks/useRemovePostVote', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useRemovePostVote: (o: never) =>
      useMutation({ mutationFn: calls.removePost, ...(o as { mutation: object }).mutation }),
  }
})
vi.mock('@/api/generated/hooks/useVoteComment', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useVoteComment: (o: never) =>
      useMutation({ mutationFn: calls.voteComment, ...(o as { mutation: object }).mutation }),
  }
})
vi.mock('@/api/generated/hooks/useRemoveCommentVote', async () => {
  const { useMutation } = await import('@tanstack/react-query')
  return {
    useRemoveCommentVote: (o: never) =>
      useMutation({ mutationFn: calls.removeComment, ...(o as { mutation: object }).mutation }),
  }
})

const FEED_KEY = [{ url: '/api/v1/posts' }, 'feed', null, 'new']
const POST_KEY = [{ url: '/api/v1/posts/:id', params: { id: 'p1' } }]
const COMMENTS_KEY = [{ url: '/api/v1/posts/comments' }, 'p1']

type Item = { id: string; score: number; myVote: number; replies?: Item[] }
const post = (score: number, myVote: number): Item => ({ id: 'p1', score, myVote })

let client: QueryClient
beforeEach(() => {
  for (const mock of [...Object.values(calls), ...Object.values(toasts)]) mock.mockReset()
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
})

const itemsOf = (data: unknown) =>
  (data as { pages: { items: Item[] }[] }).pages.flatMap((page) => page.items)

/** The Feed card of the post, and the Post screen of the same post, both read from the cache. */
function Cards() {
  const feed = useQuery({
    queryKey: FEED_KEY,
    queryFn: () => client.getQueryData(FEED_KEY) as never,
    staleTime: Infinity,
  })
  const single = useQuery({
    queryKey: POST_KEY,
    queryFn: () => client.getQueryData(POST_KEY) as never,
    staleTime: Infinity,
  })
  const card = itemsOf(feed.data)[0] as Item
  const screenPost = single.data as unknown as Item
  return (
    <>
      <section aria-label="card">
        <VoteBox kind="post" id="p1" score={card.score} myVote={card.myVote} />
      </section>
      <section aria-label="post">
        <VoteBox kind="post" id="p1" score={screenPost.score} myVote={screenPost.myVote} />
      </section>
    </>
  )
}

/** The third-level reply of the cached tree, read from the cache. */
function Tree() {
  const q = useQuery({
    queryKey: COMMENTS_KEY,
    queryFn: () => client.getQueryData(COMMENTS_KEY) as never,
    staleTime: Infinity,
  })
  const c3 = (itemsOf(q.data)[0] as Item).replies?.[0]?.replies?.[0] as Item
  return <VoteBox kind="comment" id="c3" score={c3.score} myVote={c3.myVote} />
}

function renderCards(score: number, myVote: number) {
  client.setQueryData(FEED_KEY, {
    pages: [{ items: [post(score, myVote)], nextCursor: null }],
    pageParams: [undefined],
  })
  client.setQueryData(POST_KEY, post(score, myVote))
  render(
    <QueryClientProvider client={client}>
      <Cards />
    </QueryClientProvider>,
  )
}

function scoreOf(section: string) {
  const el = screen.getByRole('region', { name: section })
  return el.querySelector('span.font-mono')?.textContent
}
const upOf = (section: string) =>
  within(screen.getByRole('region', { name: section })).getByRole('button', { name: 'Voto positivo' })
const downOf = (section: string) =>
  within(screen.getByRole('region', { name: section })).getByRole('button', { name: 'Voto negativo' })

function problem(status: number, code: string, headers = new Headers()) {
  return new ResponseError({
    data: { status, title: 'x', code, detail: 'd' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers,
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

import { within } from '@testing-library/react'

test('criterion 16 - myVote 0, up sends PUT 1; the score goes up and the up control is pressed in the card and in the Post', async () => {
  calls.votePost.mockResolvedValue({ score: 24, myVote: 1 })
  renderCards(23, 0)
  expect(upOf('card').getAttribute('aria-pressed')).toBe('false')
  await userEvent.click(upOf('card'))
  expect(calls.votePost).toHaveBeenCalledWith({ path: { id: 'p1' }, body: { value: 1 } }, expect.anything())
  await waitFor(() => expect(scoreOf('card')).toContain('24'))
  expect(scoreOf('post')).toContain('24')
  expect(upOf('card').getAttribute('aria-pressed')).toBe('true')
  expect(upOf('post').getAttribute('aria-pressed')).toBe('true')
  expect(downOf('post').getAttribute('aria-pressed')).toBe('false')
})

test('criterion 16 - myVote 1, up sends DELETE; the score goes down by one and nothing is pressed', async () => {
  calls.removePost.mockResolvedValue({ score: 22, myVote: 0 })
  renderCards(23, 1)
  await userEvent.click(upOf('post'))
  expect(calls.removePost).toHaveBeenCalledWith({ path: { id: 'p1' } }, expect.anything())
  expect(calls.votePost).not.toHaveBeenCalled()
  await waitFor(() => expect(scoreOf('post')).toContain('22'))
  expect(scoreOf('card')).toContain('22')
  expect(upOf('card').getAttribute('aria-pressed')).toBe('false')
})

test('criterion 16 - myVote 1, down sends PUT -1; the score goes down by two and down is pressed', async () => {
  calls.votePost.mockResolvedValue({ score: 21, myVote: -1 })
  renderCards(23, 1)
  await userEvent.click(downOf('post'))
  expect(calls.votePost).toHaveBeenCalledWith({ path: { id: 'p1' }, body: { value: -1 } }, expect.anything())
  await waitFor(() => expect(scoreOf('card')).toContain('21'))
  expect(downOf('card').getAttribute('aria-pressed')).toBe('true')
  expect(upOf('card').getAttribute('aria-pressed')).toBe('false')
})

test('criterion 16 - a comment at depth 3 votes with the comment labels and the tree is updated by id', async () => {
  const tree: Item = {
    id: 'c1',
    score: 1,
    myVote: 0,
    replies: [{ id: 'c2', score: 4, myVote: 0, replies: [{ id: 'c3', score: 2, myVote: 0, replies: [] }] }],
  }
  client.setQueryData(COMMENTS_KEY, { pages: [{ items: [tree], nextCursor: null }], pageParams: [undefined] })
  calls.voteComment.mockResolvedValue({ score: 3, myVote: 1 })
  render(
    <QueryClientProvider client={client}>
      <Tree />
    </QueryClientProvider>,
  )
  await userEvent.click(screen.getByRole('button', { name: 'Voto positivo no comentário' }))
  expect(calls.voteComment).toHaveBeenCalledWith(
    { path: { id: 'c3' }, body: { value: 1 } },
    expect.anything(),
  )
  await waitFor(() => expect(screen.getByText('3')).toBeTruthy())
  expect(
    screen.getByRole('button', { name: 'Voto positivo no comentário' }).getAttribute('aria-pressed'),
  ).toBe('true')
  expect(screen.getByRole('button', { name: 'Voto negativo no comentário' })).toBeTruthy()
})

test('criterion 16 - a comment vote taken back sends DELETE on the comment', async () => {
  client.setQueryData(COMMENTS_KEY, {
    pages: [{ items: [{ id: 'c1', score: 5, myVote: -1 }], nextCursor: null }],
    pageParams: [],
  })
  calls.removeComment.mockResolvedValue({ score: 6, myVote: 0 })
  render(
    <QueryClientProvider client={client}>
      <VoteBox kind="comment" id="c1" score={5} myVote={-1} />
    </QueryClientProvider>,
  )
  await userEvent.click(screen.getByRole('button', { name: 'Voto negativo no comentário' }))
  expect(calls.removeComment).toHaveBeenCalledWith({ path: { id: 'c1' } }, expect.anything())
})

test('criterion 16 - the buttons are 44 px', () => {
  renderCards(1, 0)
  expect(upOf('card').className).toContain('size-11')
  expect(downOf('card').className).toContain('size-11')
})

test('criterion 17 - while the request is in flight both controls are disabled, and free again after', async () => {
  let finish: (v: unknown) => void = () => {}
  calls.votePost.mockReturnValue(new Promise((resolve) => (finish = resolve)))
  renderCards(23, 0)
  await userEvent.click(upOf('card'))
  await waitFor(() => expect((upOf('card') as HTMLButtonElement).disabled).toBe(true))
  expect((downOf('card') as HTMLButtonElement).disabled).toBe(true)
  finish({ score: 24, myVote: 1 })
  await waitFor(() => expect((upOf('card') as HTMLButtonElement).disabled).toBe(false))
  expect((downOf('card') as HTMLButtonElement).disabled).toBe(false)
})

test.each([
  [429, 'rate_limited', 'Muitos votos em pouco tempo. Tente de novo em instantes.'],
  [403, 'forbidden', 'Você não pode votar agora.'],
])(
  'criterion 33 - a %s answer (%s) is a toast with its sentence, no strip, and keeps the score',
  async (status, code, text) => {
    calls.votePost.mockRejectedValue(problem(status, code))
    renderCards(23, 0)
    await userEvent.click(upOf('card'))
    await waitFor(() => expect(toasts.error).toHaveBeenCalledWith(text))
    expect(screen.queryByRole('alert')).toBeNull()
    expect(scoreOf('card')).toContain('23')
    expect((upOf('card') as HTMLButtonElement).disabled).toBe(false)
  },
)

test('a 429 with Retry-After says in how many seconds to vote again', async () => {
  calls.votePost.mockRejectedValue(problem(429, 'rate_limited', new Headers({ 'Retry-After': '9' })))
  renderCards(23, 0)
  await userEvent.click(upOf('card'))
  await waitFor(() =>
    expect(toasts.error).toHaveBeenCalledWith('Muitos votos em pouco tempo. Tente de novo em 9 segundos.'),
  )
})

test('criterion 17 - 409 content_removed reloads the item and shows no vote message', async () => {
  calls.votePost.mockRejectedValue(problem(409, 'content_removed'))
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  renderCards(23, 0)
  await userEvent.click(upOf('card'))
  await waitFor(() => expect(invalidate).toHaveBeenCalled())
  const keys = invalidate.mock.calls.map((call) => JSON.stringify(call[0]?.queryKey))
  expect(keys).toContain(JSON.stringify(POST_KEY))
  expect(screen.queryByRole('alert')).toBeNull()
  expect(toasts.error).not.toHaveBeenCalled()
})

test('criterion 34 - a vote that works shows no toast', async () => {
  calls.votePost.mockResolvedValue({ score: 24, myVote: 1 })
  renderCards(23, 0)
  await userEvent.click(upOf('card'))
  await waitFor(() => expect(scoreOf('card')).toContain('24'))
  expect(toasts.success).not.toHaveBeenCalled()
  expect(toasts.error).not.toHaveBeenCalled()
})
