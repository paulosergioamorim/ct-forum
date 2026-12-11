import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { ResponseError } from '@/api/client'
import type { MeResponse } from '@/api/generated/types/MeResponse'
import { AvatarError } from './avatarImage'
import { ProfileEditor } from './ProfileEditor'

const calls = vi.hoisted(() => ({
  update: vi.fn(),
  remove: vi.fn(),
  prepare: vi.fn(),
  upload: vi.fn(),
  success: vi.fn(),
  error: vi.fn(),
}))

vi.mock('@/api/generated/hooks/useUpdateMe', () => ({
  useUpdateMe: () => ({ mutate: calls.update, isPending: false }),
}))
vi.mock('@/api/generated/hooks/useRemoveAvatar', () => ({
  useRemoveAvatar: () => ({ mutate: calls.remove, isPending: false }),
}))
vi.mock('./avatarImage', async (original) => ({
  ...(await original<typeof import('./avatarImage')>()),
  prepareAvatar: calls.prepare,
}))
vi.mock('./uploadAvatar', () => ({ uploadAvatar: calls.upload }))
vi.mock('@/lib/notify', () => ({ notify: { success: calls.success, error: calls.error } }))

const C1 = '5f0c1c7e-0000-4000-8000-000000000001'
const C2 = '5f0c1c7e-0000-4000-8000-000000000002'

const me: MeResponse = {
  id: 'u1',
  nickname: 'bia_rocha',
  roles: ['STUDENT'],
  banned: false,
  courseId: C1,
  about: null,
  bio: null,
}
const courses = [
  { id: C1, name: 'Ciência da Computação' },
  { id: C2, name: 'Física' },
]

function refused(status: number, code: string) {
  return new ResponseError({
    data: { status, title: 't', code, detail: 'Detalhe.' },
    status,
    statusText: 'x',
    contentType: 'application/problem+json',
    headers: new Headers(),
    request: new Request('http://localhost/x'),
    response: new Response(),
  } as never)
}

function open(self: MeResponse = me) {
  return render(
    <QueryClientProvider client={new QueryClient()}>
      <ProfileEditor me={self} courses={courses} />
    </QueryClientProvider>,
  )
}

beforeEach(() => {
  for (const mock of Object.values(calls)) mock.mockReset()
})

test('criterion 34 - the card has the nickname, the courses and the new fields', () => {
  open()
  expect(screen.getByRole('heading', { name: 'Seu perfil' })).toBeTruthy()
  expect(screen.getByLabelText('Apelido')).toHaveProperty('value', 'bia_rocha')
  expect(screen.getByRole('button', { name: 'Ciência da Computação' }).getAttribute('aria-pressed')).toBe(
    'true',
  )
  expect(screen.getByRole('button', { name: 'Física' }).getAttribute('aria-pressed')).toBe('false')
  expect(screen.getByLabelText('Sobre você')).toBeTruthy()
  expect(screen.getByLabelText('Bio (Markdown)')).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Trocar foto' })).toBeTruthy()
  expect(screen.getByRole('button', { name: 'Salvar alterações' })).toBeTruthy()
})

test('criterion 35 - saving sends the four fields and shows "Perfil atualizado."', async () => {
  calls.update.mockImplementation((_variables, options) =>
    options.onSuccess({ ...me, about: 'Estudo Física', bio: 'oi' }),
  )
  open()
  await userEvent.type(screen.getByLabelText('Sobre você'), 'Estudo Física')
  await userEvent.type(screen.getByLabelText('Bio (Markdown)'), 'oi')
  await userEvent.click(screen.getByRole('button', { name: 'Física' }))
  await userEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))
  await waitFor(() => expect(calls.update).toHaveBeenCalled())
  expect(calls.update.mock.calls[0]?.[0]).toEqual({
    body: { nickname: 'bia_rocha', courseId: C2, about: 'Estudo Física', bio: 'oi' },
  })
  expect(await screen.findByRole('status')).toHaveProperty('textContent', 'Perfil atualizado.')
})

test('criterion 36 - a nickname in use and a malformed one say so under the field', async () => {
  calls.update.mockImplementation((_variables, options) => options.onError(refused(409, 'nickname_taken')))
  open()
  await userEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))
  expect((await screen.findByRole('alert')).textContent).toBe('Esse apelido já está em uso (nickname_taken).')
  await userEvent.clear(screen.getByLabelText('Apelido'))
  await userEvent.type(screen.getByLabelText('Apelido'), 'a b')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))
  expect((await screen.findByRole('alert')).textContent).toBe(
    'Use 3 a 30 letras, números ou _ (validation_failed).',
  )
})

test('criterion 37 - about and bio take the bounds of the schema', () => {
  open()
  expect(screen.getByLabelText('Sobre você').getAttribute('maxlength')).toBe('160')
  expect(screen.getByLabelText('Bio (Markdown)').getAttribute('maxlength')).toBe('5000')
})

test('criterion 38 - HTML and images in the bio are refused under the field', async () => {
  calls.update.mockImplementation((_variables, options) => options.onError(refused(400, 'html_not_allowed')))
  open()
  await userEvent.type(screen.getByLabelText('Bio (Markdown)'), '<b>x</b>')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))
  expect((await screen.findByRole('alert')).textContent).toBe('A bio não aceita HTML.')
})

test('criterion 39 - a picked image is prepared, sent and confirmed', async () => {
  const photo = new Blob(['x'], { type: 'image/jpeg' })
  calls.prepare.mockResolvedValue(photo)
  calls.upload.mockResolvedValue(undefined)
  open()
  const file = new File(['png'], 'foto.png', { type: 'image/png' })
  await userEvent.upload(screen.getByLabelText('Escolher foto'), file)
  await waitFor(() => expect(calls.success).toHaveBeenCalledWith('Foto atualizada.'))
  expect(calls.prepare).toHaveBeenCalledWith(file)
  expect(calls.upload).toHaveBeenCalledWith(photo)
})

test('criterion 40 - an image that cannot be used, or an upload that fails, is a toast and the photo stays', async () => {
  calls.prepare.mockRejectedValueOnce(new AvatarError('type'))
  open()
  await userEvent.upload(
    screen.getByLabelText('Escolher foto'),
    new File(['x'], 'a.png', { type: 'image/png' }),
  )
  await waitFor(() => expect(calls.error).toHaveBeenCalledWith('A foto precisa ser um JPEG, PNG ou WebP.'))
  calls.prepare.mockResolvedValueOnce(new Blob(['x']))
  calls.upload.mockRejectedValueOnce(refused(422, 'attachment_too_large'))
  await userEvent.upload(
    screen.getByLabelText('Escolher foto'),
    new File(['x'], 'b.png', { type: 'image/png' }),
  )
  await waitFor(() => expect(calls.error).toHaveBeenCalledWith('Detalhe.'))
  expect(calls.success).not.toHaveBeenCalled()
})

test('criterion 41 - "Remover foto" exists only with a photo and removes it', async () => {
  const { unmount } = open()
  expect(screen.queryByRole('button', { name: 'Remover foto' })).toBeNull()
  unmount()
  calls.remove.mockImplementation((_variables, options) => options.onSuccess())
  open({ ...me, avatarUrl: 'https://f/b.jpg' })
  await userEvent.click(screen.getByRole('button', { name: 'Remover foto' }))
  expect(calls.remove).toHaveBeenCalled()
  expect(calls.success).toHaveBeenCalledWith('Foto removida.')
})

test('criterion 42 - a ban or a limit is a toast and the form keeps what was typed', async () => {
  calls.update.mockImplementation((_variables, options) => options.onError(refused(403, 'user_banned')))
  open()
  await userEvent.type(screen.getByLabelText('Sobre você'), 'texto digitado')
  await userEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }))
  await waitFor(() => expect(calls.error).toHaveBeenCalledWith('Você não pode alterar o perfil agora.'))
  expect(screen.getByLabelText('Sobre você')).toHaveProperty('value', 'texto digitado')
})
