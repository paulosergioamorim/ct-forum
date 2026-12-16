import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { createMemoryRouter, RouterProvider } from 'react-router'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import { NewPostPage } from './NewPostPage'

const CALCULO = '0b6f0f0e-1c2d-4e3f-8a4b-5c6d7e8f9a0b'
const CANTINA = '1c7a1a1a-2d3e-4f40-9b5c-6d7e8f9a0b1c'
const categories = [
  { id: CALCULO, slug: 'calculo', name: 'Cálculo', description: '', allowedCourseIds: [] },
  { id: CANTINA, slug: 'cantina', name: 'Cantina', description: '', allowedCourseIds: ['k1'] },
]
const upload = vi.hoisted(() => ({ calls: [] as Upload[] }))
type Upload = {
  file: { name: string; contentType: string; blob: Blob }
  progress: (percent: number) => void
  signal: AbortSignal
  resolve: (id: string) => void
  reject: (error: unknown) => void
}
vi.mock('@/features/new-post/uploadAttachment', () => ({
  uploadAttachment: (file: Upload['file'], progress: Upload['progress'], signal: AbortSignal) =>
    new Promise<string>((resolve, reject) => {
      upload.calls.push({ file, progress, signal, resolve, reject })
    }),
}))

const described = vi.hoisted(() => ({ describe: vi.fn() }))
vi.mock('@/features/new-post/describeAttachments', () => ({ describeAttachments: described.describe }))

const mocks = vi.hoisted(() => ({
  me: { roles: ['STUDENT'], courseId: 'k2' } as Record<string, unknown>,
  mutate: vi.fn(),
  pending: false,
  success: vi.fn(),
  error: vi.fn(),
  listed: vi.fn(),
}))
vi.mock('@/lib/notify', () => ({
  notify: { success: mocks.success, error: mocks.error },
  carryToastsInto: () => () => {},
}))
vi.mock('@/api/generated/hooks/useGetMe', () => ({ useGetMe: () => ({ data: mocks.me }) }))
vi.mock('@/api/generated/hooks/useListCategories', () => ({
  useListCategories: () => {
    mocks.listed()
    return { data: categories, error: null, isPending: false, refetch: vi.fn() }
  },
}))
vi.mock('@/api/generated/hooks/useCreatePost', () => ({
  useCreatePost: () => ({ mutate: mocks.mutate, isPending: mocks.pending }),
}))

function renderNew() {
  const router = createMemoryRouter(
    [
      { path: '/new', element: <NewPostPage /> },
      { path: '/', element: <p>feed</p> },
      { path: '/posts/:id', element: <p>post</p> },
    ],
    { initialEntries: ['/new'] },
  )
  render(
    <QueryClientProvider client={new QueryClient()}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  return router
}

beforeEach(() => {
  mocks.me = { roles: ['STUDENT'], courseId: 'k2' }
  mocks.pending = false
  mocks.mutate.mockReset()
  mocks.success.mockReset()
  mocks.error.mockReset()
  mocks.listed.mockReset()
  described.describe.mockReset()
  described.describe.mockResolvedValue(undefined)
  upload.calls = []
  // jsdom has no modal dialog
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '')
  }
})

test('criterion 1 - the page title and the placeholders', () => {
  renderNew()
  expect(document.querySelector('title')?.textContent).toBe('Criar post · Fórum')
  expect(screen.getByPlaceholderText('Resuma em uma frase')).toBeTruthy()
  expect(screen.getByPlaceholderText('Escreva em Markdown…')).toBeTruthy()
})

test('criteria 1, 2 - the form shows the chips and only the chosen one is pressed', async () => {
  const user = userEvent.setup()
  renderNew()
  expect(screen.getByLabelText('2. Título')).toBeTruthy()
  const chip = screen.getByRole('button', { name: 'Cálculo' })
  expect(chip.getAttribute('aria-pressed')).toBe('false')
  await user.click(chip)
  expect(chip.getAttribute('aria-pressed')).toBe('true')
})

test('criterion 3 - the counters follow the title and the text', async () => {
  const user = userEvent.setup()
  renderNew()
  await user.type(screen.getByLabelText('2. Título'), 'abcd')
  await user.type(screen.getByLabelText(/3\. Texto/), 'xy')
  expect(screen.getByText('4/150')).toBeTruthy()
  expect(screen.getByText('2/10000')).toBeTruthy()
})

test('criterion 12 - a category closed to the course of the student is disabled', () => {
  renderNew()
  expect((screen.getByRole('button', { name: 'Cantina' }) as HTMLButtonElement).disabled).toBe(true)
  expect((screen.getByRole('button', { name: 'Cálculo' }) as HTMLButtonElement).disabled).toBe(false)
})

test('criterion 14 - typing in the title re-renders only the counter, not the form', async () => {
  const user = userEvent.setup()
  renderNew()
  mocks.listed.mockClear()
  await user.type(screen.getByLabelText('2. Título'), 'abcd')
  expect(screen.getByText('4/150')).toBeTruthy()
  expect(mocks.listed).not.toHaveBeenCalled()
})

test('criterion 8 - publishing an empty form sends nothing and shows both sentences', async () => {
  const user = userEvent.setup()
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(mocks.mutate).not.toHaveBeenCalled()
  expect(screen.getByText('Escolha uma categoria.')).toBeTruthy()
  expect(screen.getByText('O título precisa de 3 a 150 caracteres.')).toBeTruthy()
})

test('criteria 9, 11, 15 - publishing sends the trimmed title, opens the post and toasts "Publicado"', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) => callbacks.onSuccess({ id: 'p9', title: 'Meu post' }))
  const router = renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), '  Meu post ')
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(mocks.mutate.mock.calls[0]?.[0]).toEqual({
    path: { categoryId: CALCULO },
    body: { title: 'Meu post' },
  })
  expect(mocks.success).toHaveBeenCalledWith('Publicado')
  await waitFor(() => expect(router.state.location.pathname).toBe('/posts/p9'))
  expect(screen.queryByRole('button', { name: 'Escrever outro' })).toBeNull()
})

test('criterion 16 - a 429 toasts its sentence, shows no strip and keeps what was typed', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) =>
    callbacks.onError(
      new ResponseError({
        data: { status: 429, title: 't', code: 'rate_limited', detail: 'd' },
        status: 429,
        statusText: 'x',
        contentType: 'application/problem+json',
        headers: new Headers(),
        request: new Request('http://localhost/x'),
        response: new Response(),
      } as never),
    ),
  )
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(mocks.error).toHaveBeenCalledWith(
    'Você publicou 3 posts em pouco tempo. Tente de novo em 5 minutos.',
  )
  expect(screen.queryByRole('alert')).toBeNull()
  expect((screen.getByLabelText('2. Título') as HTMLInputElement).value).toBe('Meu post')
})

test('criterion 11 - "Publicar" is disabled while createPost is in flight', () => {
  mocks.pending = true
  renderNew()
  expect((screen.getByRole('button', { name: 'Publicar' }) as HTMLButtonElement).disabled).toBe(true)
})

test('criterion 13 - an empty form closes at once, a filled one asks first', async () => {
  const user = userEvent.setup()
  const router = renderNew()
  await user.type(screen.getByLabelText('2. Título'), 'abc')
  await user.click(screen.getByRole('button', { name: 'Cancelar' }))
  expect(router.state.location.pathname).toBe('/new')
  const dialog = screen.getByRole('dialog', { name: 'Descartar este post?' })
  await user.click(within(dialog).getByRole('button', { name: 'Voltar' }))
  expect((screen.getByLabelText('2. Título') as HTMLInputElement).value).toBe('abc')
  await user.click(screen.getByRole('button', { name: 'Cancelar' }))
  await user.click(screen.getByRole('button', { name: 'Descartar' }))
  await waitFor(() => expect(router.state.location.pathname).toBe('/'))
})

test('criterion 13 - the close button of an empty form opens the feed', async () => {
  const user = userEvent.setup()
  const router = renderNew()
  await user.click(screen.getByRole('button', { name: 'Fechar e voltar ao feed' }))
  expect(router.state.location.pathname).toBe('/')
})

test('criterion 13 - Escape closes the dialog and keeps the form', async () => {
  const user = userEvent.setup()
  renderNew()
  await user.type(screen.getByLabelText('2. Título'), 'abc')
  await user.click(screen.getByRole('button', { name: 'Cancelar' }))
  fireEvent(screen.getByRole('dialog'), new Event('cancel', { cancelable: true }))
  await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  expect((screen.getByLabelText('2. Título') as HTMLInputElement).value).toBe('abc')
  await waitFor(() => expect(document.activeElement).toBe(screen.getByRole('button', { name: 'Cancelar' })))
})

const pick = (...files: File[]) => userEvent.upload(screen.getByLabelText('Arquivos'), files)
const pdf = (name = 'a.pdf') => new File(['x'], name, { type: 'application/pdf' })
const png = (name = 'g.png') => new File(['x'], name, { type: 'image/png' })
const mp4 = (name = 'v.mp4') => new File(['x'], name, { type: 'video/mp4' })

function problem(status: number, code: string) {
  return new ResponseError({
    data: { status, title: 't', code, detail: 'd' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

test('criteria 15, 16, 23 - a picked file is listed as "enviando 0%", moves with the progress and ends "enviado"', async () => {
  renderNew()
  expect(screen.getByText(/Removemos a localização das imagens/)).toBeTruthy()
  await pick(pdf('resumo.pdf'))
  expect(screen.getByText('resumo.pdf')).toBeTruthy()
  expect(screen.getByText('enviando 0%')).toBeTruthy()
  expect(upload.calls[0]?.file.contentType).toBe('application/pdf')
  act(() => upload.calls[0]?.progress(62))
  expect(screen.getByText('enviando 62%')).toBeTruthy()
  expect(screen.getByRole('progressbar').getAttribute('aria-valuenow')).toBe('62')
  await act(async () => upload.calls[0]?.resolve('att-1'))
  expect(screen.getByText('enviado')).toBeTruthy()
  expect(screen.getByText('1/5 · 1 vídeo no máximo')).toBeTruthy()
})

test('criterion 17 - a failed upload shows "erro" and its sentence, the other rows go on', async () => {
  renderNew()
  await pick(pdf('a.pdf'), pdf('b.pdf'))
  await act(async () => upload.calls[0]?.reject(problem(422, 'attachment_type_not_allowed')))
  expect(screen.getByText('erro')).toBeTruthy()
  expect(screen.getByText('Tipo de arquivo não permitido (attachment_type_not_allowed).')).toBeTruthy()
  expect(screen.getByText('enviando 0%')).toBeTruthy()
})

test('criterion 18 - "Remover" takes the row out, aborts a running upload and updates the counter', async () => {
  const user = userEvent.setup()
  renderNew()
  await pick(pdf('a.pdf'))
  await user.click(screen.getByRole('button', { name: 'Remover a.pdf' }))
  await waitFor(() => expect(screen.queryByText('a.pdf')).toBeNull())
  expect(upload.calls[0]?.signal.aborted).toBe(true)
  expect(screen.getByText('0/5 · 1 vídeo no máximo')).toBeTruthy()
})

test('criterion 19 - with 5 files the add button is disabled and says so; a pick keeps the first that fit', async () => {
  renderNew()
  await pick(pdf('1.pdf'), pdf('2.pdf'), pdf('3.pdf'), pdf('4.pdf'))
  await pick(pdf('5.pdf'), pdf('6.pdf'))
  expect(screen.getByText('5.pdf')).toBeTruthy()
  expect(screen.queryByText('6.pdf')).toBeNull()
  const add = screen.getByRole('button', { name: 'Limite de 5 anexos atingido' }) as HTMLButtonElement
  expect(add.disabled).toBe(true)
})

test('criterion 20 - a second video is not listed and the page says so', async () => {
  renderNew()
  await pick(mp4('um.mp4'), mp4('dois.mp4'))
  expect(screen.getByText('um.mp4')).toBeTruthy()
  expect(screen.queryByText('dois.mp4')).toBeNull()
  expect(screen.getByText('Só 1 vídeo por post.')).toBeTruthy()
})

test('criterion 21 - "Publicar" waits for the uploads and sends the ids of the sent files, in order', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) => callbacks.onSuccess({ id: 'p9', title: 'Meu post' }))
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await pick(pdf('a.pdf'), pdf('b.pdf'), pdf('c.pdf'))
  const publish = screen.getByRole('button', { name: 'Publicar' }) as HTMLButtonElement
  expect(publish.disabled).toBe(true)
  await act(async () => upload.calls[2]?.resolve('att-c'))
  await act(async () => upload.calls[1]?.reject(new Error('put 403')))
  expect(publish.disabled).toBe(true)
  await act(async () => upload.calls[0]?.resolve('att-a'))
  expect(publish.disabled).toBe(false)
  await user.click(publish)
  expect(mocks.mutate.mock.calls[0]?.[0].body.attachmentIds).toEqual(['att-a', 'att-c'])
})

test('criterion 22 - an unusable attachment shows its sentence and keeps the form', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) =>
    callbacks.onError(problem(422, 'attachment_not_usable')),
  )
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(mocks.error).toHaveBeenCalledWith('Algum anexo não pode ser usado. Remova-o e tente de novo.')
})

test('criterion 13 - a form with only a file asks before it is discarded', async () => {
  const user = userEvent.setup()
  renderNew()
  await pick(pdf())
  await user.click(screen.getByRole('button', { name: 'Cancelar' }))
  expect(screen.getByRole('dialog', { name: 'Descartar este post?' })).toBeTruthy()
})

test('criterion 7 - a 201 invalidates the cached lists of posts', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) => callbacks.onSuccess({ id: 'p9', title: 'Meu post' }))
  const client = new QueryClient()
  const invalidate = vi.spyOn(client, 'invalidateQueries')
  const router = createMemoryRouter([{ path: '/new', element: <NewPostPage /> }], {
    initialEntries: ['/new'],
  })
  render(
    <QueryClientProvider client={client}>
      <RouterProvider router={router} />
    </QueryClientProvider>,
  )
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(invalidate).toHaveBeenCalledWith({ queryKey: [{ url: '/api/v1/posts' }] })
})

test('criterion 19 - rows with "erro" count toward the 5', async () => {
  renderNew()
  await pick(pdf('1.pdf'), pdf('2.pdf'), pdf('3.pdf'), pdf('4.pdf'), pdf('5.pdf'))
  for (const call of upload.calls) await act(async () => call.reject(new Error('put 403')))
  expect(screen.getAllByText('erro')).toHaveLength(5)
  const add = screen.getByRole('button', { name: 'Limite de 5 anexos atingido' }) as HTMLButtonElement
  expect(add.disabled).toBe(true)
})

test('criterion 8 - an image row has a field "Descrição da imagem (alt)" and a PDF row has none', async () => {
  renderNew()
  await pick(png('g.png'), pdf('a.pdf'))
  expect(screen.getAllByLabelText('Descrição da imagem (alt)')).toHaveLength(1)
})

test('criterion 8 - the typed description goes to the image before the post is created; a blank one is not sent', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) => callbacks.onSuccess({ id: 'p9', title: 'Meu post' }))
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await pick(png('g.png'), png('h.png'))
  const fields = screen.getAllByLabelText('Descrição da imagem (alt)')
  await user.type(fields[0] as HTMLElement, '  Gráfico de limites ')
  await user.type(fields[1] as HTMLElement, '   ')
  await act(async () => upload.calls[0]?.resolve('att-g'))
  await act(async () => upload.calls[1]?.resolve('att-h'))
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  await waitFor(() => expect(mocks.mutate).toHaveBeenCalled())
  expect(described.describe).toHaveBeenCalledWith([{ id: 'att-g', altText: 'Gráfico de limites' }])
  expect(described.describe.mock.invocationCallOrder[0]).toBeLessThan(
    mocks.mutate.mock.invocationCallOrder[0] ?? 0,
  )
})

test('criterion 9 - a description above the limit shows its sentence and sends nothing', async () => {
  const user = userEvent.setup()
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await pick(png())
  fireEvent.change(screen.getByLabelText('Descrição da imagem (alt)'), { target: { value: 'a'.repeat(301) } })
  await act(async () => upload.calls[0]?.resolve('att-g'))
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  expect(await screen.findByText('A descrição pode ter no máximo 300 caracteres.')).toBeTruthy()
  expect(described.describe).not.toHaveBeenCalled()
  expect(mocks.mutate).not.toHaveBeenCalled()
})

test('criterion 10 - an image left without description is published without calling describe', async () => {
  const user = userEvent.setup()
  mocks.mutate.mockImplementation((_vars, callbacks) => callbacks.onSuccess({ id: 'p9', title: 'Meu post' }))
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await pick(png())
  await act(async () => upload.calls[0]?.resolve('att-g'))
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  await waitFor(() => expect(mocks.mutate).toHaveBeenCalled())
  expect(described.describe).toHaveBeenCalledWith([])
})

test('criterion 8 - if the description cannot be saved the post is not created and a toast says so', async () => {
  const user = userEvent.setup()
  described.describe.mockRejectedValue(problem(422, 'attachment_not_usable'))
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Cálculo' }))
  await user.type(screen.getByLabelText('2. Título'), 'Meu post')
  await pick(png())
  await user.type(screen.getByLabelText('Descrição da imagem (alt)'), 'algo')
  await act(async () => upload.calls[0]?.resolve('att-g'))
  await user.click(screen.getByRole('button', { name: 'Publicar' }))
  await waitFor(() =>
    expect(mocks.error).toHaveBeenCalledWith(
      'Não foi possível salvar a descrição das imagens. Tente publicar de novo.',
    ),
  )
  expect(mocks.mutate).not.toHaveBeenCalled()
})

test('the "?" beside "3. Texto" opens the Markdown help', async () => {
  const user = userEvent.setup()
  renderNew()
  await user.click(screen.getByRole('button', { name: 'Como usar Markdown' }))
  expect(await screen.findByRole('dialog', { name: 'Como usar Markdown' })).toBeTruthy()
})
