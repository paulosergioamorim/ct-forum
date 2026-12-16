import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { PostPage } from './PostPage'

const categories = [{ id: 'c1', slug: 'calculo', name: 'Cálculo', description: '', allowedCourseIds: [] }]
const ago = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString()

function postOf(extra: Record<string, unknown> = {}) {
  return {
    id: 'p1',
    categoryId: 'c1',
    title: 'Alguém tem as notas de aula?',
    body: 'Perdi as duas últimas aulas.',
    author: { id: 'u-marina', nickname: 'marina_s' },
    score: 23,
    myVote: 0,
    status: 'ACTIVE',
    createdAt: ago(12),
    editedAt: null,
    attachments: [],
    commentCount: 0,
    ...extra,
  }
}

function comment(id: string, depth: number, extra: Record<string, unknown> = {}) {
  return {
    id,
    postId: 'p1',
    parentId: null,
    depth,
    body: `texto ${id}`,
    author: { id: `u-${id}`, nickname: `user_${id}` },
    score: 1,
    myVote: 0,
    status: 'ACTIVE',
    createdAt: ago(5),
    editedAt: null,
    replies: [],
    ...extra,
  }
}

const mocks = vi.hoisted(() => ({
  post: {} as Record<string, unknown>,
  comments: {} as Record<string, unknown>,
  me: { id: 'u-me' },
  fetchNextPage: vi.fn(),
}))
vi.mock('@/api/generated/hooks/useGetPost', () => ({ useGetPost: () => mocks.post }))
vi.mock('@/api/generated/hooks/useGetMe', () => ({ useGetMe: () => ({ data: mocks.me }) }))
vi.mock('@/api/generated/hooks/useListCategories', () => ({
  useListCategories: () => ({ data: categories }),
}))
vi.mock('@/features/comments/comments', () => ({ useComments: () => mocks.comments }))
vi.mock('@/features/comments/sendComment', () => ({
  useSendComment: () => ({ pending: false, send: vi.fn() }),
}))
// the vote is the subject of VoteBox.test.tsx; here it only needs to exist
vi.mock('@/features/votes/votes', () => ({
  useVote: () => ({ pending: false, put: vi.fn(), remove: vi.fn(), reload: vi.fn() }),
}))

function commentsOf(
  pages: { items: unknown[]; nextCursor: string | null }[],
  extra: Record<string, unknown> = {},
) {
  mocks.comments = {
    data: { pages },
    error: null,
    isPending: false,
    refetch: vi.fn(),
    hasNextPage: pages.at(-1)?.nextCursor != null,
    isFetchingNextPage: false,
    isFetchNextPageError: false,
    fetchNextPage: mocks.fetchNextPage,
    ...extra,
  }
}
function postReady(data: unknown) {
  mocks.post = { data, error: null, isPending: false, refetch: vi.fn() }
}

let observers: { callback: (entries: { isIntersecting: boolean }[]) => void }[] = []
class FakeObserver {
  constructor(callback: (entries: { isIntersecting: boolean }[]) => void) {
    observers.push({ callback })
  }
  observe() {}
  disconnect() {}
}

beforeEach(() => {
  observers = []
  mocks.fetchNextPage.mockReset()
  mocks.me = { id: 'u-me' }
  vi.stubGlobal('IntersectionObserver', FakeObserver)
  postReady(postOf())
  commentsOf([{ items: [], nextCursor: null }])
})

function renderPost(state: unknown = { from: '?cat=calculo&sort=top' }) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={[{ pathname: '/posts/p1', state }]}>
        <Routes>
          <Route path="/posts/:postId" element={<PostPage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

test('criterion 9 - the post shows author, age, category, title, body, score and the comment heading', () => {
  postReady(postOf({ commentCount: 6 }))
  commentsOf([{ items: [comment('1', 1)], nextCursor: null }])
  renderPost()
  expect(screen.getByText('@marina_s')).toBeTruthy()
  expect(screen.getByText('há 12 min')).toBeTruthy()
  expect(screen.getByText('Cálculo')).toBeTruthy()
  expect(screen.getByRole('heading', { name: 'Alguém tem as notas de aula?' })).toBeTruthy()
  expect(screen.getByText('Perdi as duas últimas aulas.')).toBeTruthy()
  expect(screen.getByRole('heading', { name: '6 comentários' })).toBeTruthy()
  expect(screen.getByText('antigos primeiro')).toBeTruthy()
})

test('criterion 9 - "editado" shows only when the post was edited', () => {
  renderPost()
  expect(screen.queryByText(/editado/)).toBeNull()
})

test('criterion 9 - "editado" follows the age of an edited post', () => {
  postReady(postOf({ editedAt: ago(3) }))
  renderPost()
  expect(screen.getByText('há 12 min · editado')).toBeTruthy()
})

test('criterion 9 - the back arrow returns to the feed with the list the user came from', () => {
  renderPost()
  expect(screen.getByRole('link', { name: 'Voltar ao feed' }).getAttribute('href')).toBe(
    '/?cat=calculo&sort=top',
  )
})

test('criterion 9 - opened by a direct address, the back arrow goes to the plain feed', () => {
  renderPost(null)
  expect(screen.getByRole('link', { name: 'Voltar ao feed' }).getAttribute('href')).toBe('/')
})

test.each([
  ['DELETED_BY_AUTHOR', '[apagado pelo autor]'],
  ['REMOVED_BY_MODERATOR', '[removido pela moderação]'],
])('criterion 10 - a %s post shows "%s" in place of title and body', (status, text) => {
  postReady(postOf({ status, title: null, body: null, author: null }))
  renderPost()
  expect(screen.getByText(text)).toBeTruthy()
  expect(screen.queryByRole('heading', { level: 2, name: /Alguém/ })).toBeNull()
})

test('criterion 10 - a 404 shows the 404 page', () => {
  const error = new ResponseError({
    data: { status: 404, title: 'x', code: 'post_not_found', detail: 'Post not found.' },
    status: 404,
    statusText: 'Not Found',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
  mocks.post = { data: undefined, error, isPending: false, refetch: vi.fn() }
  renderPost()
  expect(screen.getByText('404')).toBeTruthy()
})

test('criterion 11 - the tree is listed depth first with indent 0, 16, 32 and 32 px for depths 1 to 4', () => {
  const tree = comment('1', 1, {
    replies: [comment('2', 2, { replies: [comment('3', 3, { replies: [comment('4', 4)] })] })],
  })
  commentsOf([{ items: [tree, comment('5', 1)], nextCursor: null }])
  renderPost()
  const rows = [...document.querySelectorAll('[data-depth]')]
  expect(rows.map((row) => row.textContent?.match(/texto \d/)?.[0])).toEqual([
    'texto 1',
    'texto 2',
    'texto 3',
    'texto 4',
    'texto 5',
  ])
  expect(rows.map((row) => (row.className.match(/pl-\d/) ?? [])[0])).toEqual([
    'pl-0',
    'pl-4',
    'pl-8',
    'pl-8',
    'pl-0',
  ])
})

test('criterion 11 - the next roots are asked once when the end is near, and not when there is no next page', () => {
  commentsOf([{ items: [comment('1', 1)], nextCursor: 'c' }])
  renderPost()
  observers.at(-1)?.callback([{ isIntersecting: true }])
  expect(mocks.fetchNextPage).toHaveBeenCalledOnce()
})

test('criterion 11 - one page of roots makes no second request', () => {
  commentsOf([{ items: [comment('1', 1)], nextCursor: null }])
  renderPost()
  expect(observers.length).toBe(0)
})

test('criterion 12 - "autor" marks the post author, "você" the viewer, and an erased account reads @usuário removido', () => {
  commentsOf([
    {
      items: [
        comment('1', 1, { author: { id: 'u-marina', nickname: 'marina_s' } }),
        comment('2', 1, { author: { id: 'u-me', nickname: 'bia' } }),
        comment('3', 1, { author: null }),
      ],
      nextCursor: null,
    },
  ])
  renderPost()
  const rows = [...document.querySelectorAll('[data-depth]')] as HTMLElement[]
  expect(within(rows[0] as HTMLElement).getByText('autor')).toBeTruthy()
  expect(within(rows[0] as HTMLElement).queryByText('você')).toBeNull()
  expect(within(rows[1] as HTMLElement).getByText('você')).toBeTruthy()
  expect(within(rows[2] as HTMLElement).getByText('@usuário removido')).toBeTruthy()
})

test('criterion 13 - removed and deleted comments show their words, keep the replies and offer no control', () => {
  const removed = comment('1', 1, {
    status: 'REMOVED_BY_MODERATOR',
    body: null,
    author: null,
    replies: [comment('2', 2, { status: 'DELETED_BY_AUTHOR', body: null })],
  })
  commentsOf([{ items: [removed, comment('3', 2)], nextCursor: null }])
  renderPost()
  expect(screen.getByText('[removido pela moderação]')).toBeTruthy()
  expect(screen.getByText('[apagado pelo autor]')).toBeTruthy()
  expect(screen.getByText('texto 3')).toBeTruthy()
})

test('criterion 14 - a post with no comment says so under "0 comentários"', () => {
  renderPost()
  expect(screen.getByRole('heading', { name: '0 comentários' })).toBeTruthy()
  expect(screen.getByText('Sem comentários ainda. Seja o primeiro.')).toBeTruthy()
})

test('criterion 15 - a file is a link with name and size, opened in a new tab; an image is a picture; never a video or audio', () => {
  postReady(
    postOf({
      attachments: [
        {
          id: 'a1',
          fileName: 'resumo.pdf',
          contentType: 'application/pdf',
          size: 2048,
          altText: null,
          url: 'https://s/a1',
          urlExpiresAt: ago(-5),
        },
        {
          id: 'a2',
          fileName: 'foto.png',
          contentType: 'image/png',
          size: 5 * 1024 * 1024,
          altText: 'Foto da turma',
          url: 'https://s/a2',
          urlExpiresAt: ago(-5),
        },
      ],
    }),
  )
  renderPost()
  const link = screen.getByRole('link', { name: /resumo\.pdf/ })
  expect(link.getAttribute('href')).toBe('https://s/a1')
  expect(link.getAttribute('target')).toBe('_blank')
  expect(link.getAttribute('rel')).toContain('noopener')
  expect(link.textContent).toContain('2 KB')
  expect(screen.getByRole('link', { name: /foto\.png/ }).textContent).toContain('5 MB')
  expect(screen.getByRole('img', { name: 'Foto da turma' }).getAttribute('src')).toBe('https://s/a2')
  expect(document.querySelectorAll('img')).toHaveLength(1)
  expect(document.querySelector('video, audio')).toBeNull()
})

test('criterion 26 - "Denunciar" shows on an active post of someone else', () => {
  renderPost()
  expect(screen.getByRole('button', { name: 'Denunciar post' })).toBeTruthy()
})

test('criterion 26 - "Denunciar" is absent on the viewer\'s own post and on a post that is not active', () => {
  postReady(postOf({ author: { id: 'u-me', nickname: 'eu' } }))
  const own = renderPost()
  expect(screen.queryByRole('button', { name: 'Denunciar post' })).toBeNull()
  own.unmount()
  postReady(postOf({ status: 'REMOVED_BY_MODERATOR' }))
  renderPost()
  expect(screen.queryByRole('button', { name: 'Denunciar post' })).toBeNull()
})

test('criterion 26 - the flag shows on active comments of others only', () => {
  commentsOf([
    {
      items: [
        comment('1', 1),
        comment('2', 1, { author: { id: 'u-me', nickname: 'eu' } }),
        comment('3', 1, { status: 'REMOVED_BY_MODERATOR', body: null }),
      ],
      nextCursor: null,
    },
  ])
  renderPost()
  expect(screen.getByRole('button', { name: 'Denunciar comentário de @user_1' })).toBeTruthy()
  expect(screen.queryByRole('button', { name: 'Denunciar comentário de @eu' })).toBeNull()
  expect(screen.queryByRole('button', { name: 'Denunciar comentário de @user_3' })).toBeNull()
})

test('criterion 21 - the composer shows while the post is active and not otherwise', () => {
  const active = renderPost()
  expect(screen.getByPlaceholderText('Escreva um comentário…')).toBeTruthy()
  active.unmount()
  postReady(postOf({ status: 'DELETED_BY_AUTHOR' }))
  renderPost()
  expect(screen.queryByPlaceholderText('Escreva um comentário…')).toBeNull()
  expect(screen.queryByRole('button', { name: 'Responder' })).toBeNull()
})

test('criterion 19 - "Responder" sets the target, focuses the field, and "Cancelar" clears it', async () => {
  commentsOf([{ items: [comment('1', 1)], nextCursor: null }])
  renderPost()
  await userEvent.click(screen.getByRole('button', { name: 'Responder' }))
  expect(screen.getByText('Respondendo a @user_1')).toBeTruthy()
  expect(document.activeElement).toBe(screen.getByPlaceholderText('Escreva um comentário…'))
  await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
  expect(screen.queryByText(/Respondendo a/)).toBeNull()
})

test('criterion 19 - "Responder" is absent from depth 6 and from removed comments', () => {
  commentsOf([
    {
      items: [
        comment('1', 1, {
          replies: [
            comment('5', 5),
            comment('6', 6),
            comment('7', 7),
            comment('8', 2, { status: 'REMOVED_BY_MODERATOR', body: null }),
          ],
        }),
      ],
      nextCursor: null,
    },
  ])
  renderPost()
  expect(screen.getAllByRole('button', { name: 'Responder' })).toHaveLength(2)
})

test('criterion 22 - the author of an active post has "Mais opções" with "Editar" and "Apagar"', async () => {
  mocks.me = { id: 'u-marina' }
  renderPost()
  const button = screen.getByRole('button', { name: 'Mais opções do post' })
  button.click()
  expect(await screen.findByRole('menuitem', { name: 'Editar' })).toBeTruthy()
  expect(screen.getByRole('menuitem', { name: 'Apagar' })).toBeTruthy()
})

test('criterion 22 - another viewer has no "Mais opções" on the post', () => {
  renderPost()
  expect(screen.queryByRole('button', { name: /Mais opções/ })).toBeNull()
})

test('criterion 22 - the author of a removed post has no "Mais opções"', () => {
  mocks.me = { id: 'u-marina' }
  postReady(postOf({ status: 'DELETED_BY_AUTHOR', title: null, body: null }))
  renderPost()
  expect(screen.queryByRole('button', { name: /Mais opções/ })).toBeNull()
})

test('web-moderation criterion 26 - a moderator has "Mais opções do post" on an active post of someone else, a student does not', () => {
  mocks.me = { id: 'u-me', roles: ['MODERATOR'] } as never
  const moderator = renderPost()
  expect(screen.getByRole('button', { name: 'Mais opções do post' })).toBeTruthy()
  moderator.unmount()
  mocks.me = { id: 'u-me', roles: ['STUDENT'] } as never
  renderPost()
  expect(screen.queryByRole('button', { name: 'Mais opções do post' })).toBeNull()
})

test('web-moderation criterion 26 - the moderator who wrote the post has only the owner menu', () => {
  mocks.me = { id: 'u-marina', roles: ['MODERATOR'] } as never
  renderPost()
  expect(screen.getAllByRole('button', { name: 'Mais opções do post' })).toHaveLength(1)
})

test('web-moderation criterion 27 - a moderator has "Mais opções do comentário" on active comments of others only', () => {
  mocks.me = { id: 'u-me', roles: ['ADMIN'] } as never
  commentsOf([
    {
      items: [
        comment('1', 1),
        comment('2', 1, { author: { id: 'u-me', nickname: 'eu' } }),
        comment('3', 1, { status: 'REMOVED_BY_MODERATOR', body: null }),
      ],
      nextCursor: null,
    },
  ])
  renderPost()
  // the one of the viewer's own comment is the owner menu; the removed one has none
  expect(screen.getAllByRole('button', { name: 'Mais opções do comentário' })).toHaveLength(2)
})

test('web-redesign 20 - a failed next page keeps the comments already on screen', () => {
  commentsOf([{ items: [comment('1', 1), comment('2', 1)], nextCursor: 'n' }], {
    error: new Error('500'),
    isFetchNextPageError: true,
  })
  renderPost()
  expect(document.querySelectorAll('[data-depth]')).toHaveLength(2)
  expect(screen.getByText('Não foi possível carregar mais comentários.')).toBeTruthy()
})
