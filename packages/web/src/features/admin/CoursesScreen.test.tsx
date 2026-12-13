import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { CoursesScreen } from './CoursesScreen'
import { answer, refused, show } from './testing'

const api = vi.hoisted(() => ({ listCourses: vi.fn(), createCourse: vi.fn(), updateCourse: vi.fn() }))
const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/api/generated/clients/listCourses', () => ({ listCourses: api.listCourses }))
vi.mock('@/api/generated/clients/createCourse', () => ({ createCourse: api.createCourse }))
vi.mock('@/api/generated/clients/updateCourse', () => ({ updateCourse: api.updateCourse }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))

const FISICA = { id: '0192f3a0-7b5e-7c11-9a42-000000000001', name: 'Física' }
const CIVIL = { id: '0192f3a0-7b5e-7c11-9a42-000000000002', name: 'Engenharia Civil' }

beforeEach(() => {
  vi.resetAllMocks()
  api.listCourses.mockReturnValue(answer([FISICA, CIVIL]))
})

const field = () => screen.getByLabelText('Novo curso') as HTMLInputElement
const names = () => screen.getAllByRole('listitem').map((item) => item.textContent)

async function create(name: string) {
  if (name) await userEvent.type(field(), name)
  await userEvent.click(screen.getByRole('button', { name: 'Criar curso' }))
}

test('criterion 5 - the courses are listed in the order the API answers', async () => {
  show(<CoursesScreen />)
  await screen.findByText('Física')
  expect(within(screen.getByRole('list')).getAllByRole('listitem')).toHaveLength(2)
  expect(names()[0]).toContain('Física')
  expect(names()[1]).toContain('Engenharia Civil')
})

test('criterion 7 - a created course clears the field, is listed and says "Curso criado"', async () => {
  show(<CoursesScreen />)
  await screen.findByText('Física')
  api.createCourse.mockReturnValue(answer({ id: 'c3', name: 'Arquitetura' }))
  api.listCourses.mockReturnValue(answer([FISICA, CIVIL, { id: 'c3', name: 'Arquitetura' }]))
  await create('  Arquitetura ')
  expect(await screen.findByText('Arquitetura')).toBeTruthy()
  expect(api.createCourse.mock.calls[0]?.[0]).toMatchObject({ body: { name: 'Arquitetura' } })
  expect(field().value).toBe('')
  expect(toasts.success).toHaveBeenCalledWith('Curso criado')
})

test('criterion 8 - an empty name stays under the field and nothing is sent', async () => {
  show(<CoursesScreen />)
  await create('')
  expect((await screen.findByRole('alert')).textContent).toBe('O nome do curso não pode ficar vazio.')
  expect(api.createCourse).not.toHaveBeenCalled()
})

test('criterion 10 - a taken name is a toast and keeps what was typed', async () => {
  show(<CoursesScreen />)
  api.createCourse.mockReturnValue(refused(409, 'course_name_taken'))
  await create('Física')
  await waitFor(() =>
    expect(toasts.error).toHaveBeenCalledWith('Já existe um curso com esse nome (course_name_taken).'),
  )
  expect(field().value).toBe('Física')
})

test('criterion 11 - a list that does not load shows the error with a retry, in its place', async () => {
  api.listCourses.mockReturnValue(refused(500, 'internal_error'))
  show(<CoursesScreen />)
  expect((await screen.findByRole('alert')).textContent).toContain('Detalhe.')
  expect(screen.getByRole('button', { name: 'Tentar novamente' })).toBeTruthy()
  expect(field()).toBeTruthy()
})

test('criterion 11 - while the list loads it says so', () => {
  api.listCourses.mockReturnValue({ unwrap: () => new Promise(() => {}) })
  show(<CoursesScreen />)
  expect(screen.getByRole('status').textContent).toBe('Carregando…')
})

test('criterion 12 - no course says "Nenhum curso" and keeps the form', async () => {
  api.listCourses.mockReturnValue(answer([]))
  show(<CoursesScreen />)
  expect(await screen.findByText('Nenhum curso')).toBeTruthy()
  expect(field()).toBeTruthy()
})

test('criterion 13 - the button that sent is disabled while the answer does not come', async () => {
  api.createCourse.mockReturnValue({ unwrap: () => new Promise(() => {}) })
  show(<CoursesScreen />)
  await create('Arquitetura')
  expect(screen.getByRole('button', { name: 'Criar curso' })).toHaveProperty('disabled', true)
})

test('criterion 14 - the list and the form are two columns only from 1024 px', () => {
  show(<CoursesScreen />)
  const grid = field().closest('form')?.parentElement
  expect(grid?.className.split(' ')).toContain('lg:grid')
  expect(grid?.className.split(' ')).toContain('lg:grid-cols-[minmax(0,1fr)_18rem]')
  expect(grid?.className).not.toMatch(/(^| )((sm|md):)?grid/)
  expect(grid?.lastElementChild).toBe(field().closest('form'))
})

const editing = () => screen.queryAllByLabelText('Nome do curso') as HTMLInputElement[]

async function edit(course: string) {
  await userEvent.click(await screen.findByRole('button', { name: `Editar ${course}` }))
}

async function rename(name: string) {
  const [input] = editing()
  if (!input) throw new Error('nothing is being edited')
  await userEvent.clear(input)
  if (name) await userEvent.type(input, name)
  await userEvent.click(screen.getByRole('button', { name: 'Salvar' }))
}

test('criterion 15 - "Editar" opens the card with the name, and closes the other one unsaved', async () => {
  show(<CoursesScreen />)
  await edit('Física')
  expect(editing().map((input) => input.value)).toEqual(['Física'])
  await userEvent.type(editing()[0] as HTMLInputElement, ' teórica')
  await edit('Engenharia Civil')
  expect(editing().map((input) => input.value)).toEqual(['Engenharia Civil'])
  expect(screen.getByText('Física')).toBeTruthy()
  expect(api.updateCourse).not.toHaveBeenCalled()
})

test('criterion 16 - "Salvar" renames, closes, reads the list again and says "Curso salvo"', async () => {
  show(<CoursesScreen />)
  await edit('Física')
  api.updateCourse.mockReturnValue(answer({ ...FISICA, name: 'Física Médica' }))
  api.listCourses.mockReturnValue(answer([{ ...FISICA, name: 'Física Médica' }, CIVIL]))
  await rename(' Física Médica ')
  expect(await screen.findByText('Física Médica')).toBeTruthy()
  expect(api.updateCourse.mock.calls[0]?.[0]).toMatchObject({
    path: { id: FISICA.id },
    body: { name: 'Física Médica' },
  })
  expect(editing()).toEqual([])
  expect(toasts.success).toHaveBeenCalledWith('Curso salvo')
})

test('criterion 17 - "Cancelar" closes without sending, with the name from before', async () => {
  show(<CoursesScreen />)
  await edit('Física')
  await userEvent.type(editing()[0] as HTMLInputElement, ' teórica')
  await userEvent.click(screen.getByRole('button', { name: 'Cancelar' }))
  expect(editing()).toEqual([])
  expect(screen.getByText('Física')).toBeTruthy()
  expect(api.updateCourse).not.toHaveBeenCalled()
})

test.each([
  ['', 'O nome do curso não pode ficar vazio.'],
  ['ab', 'O nome do curso precisa de 3 a 80 caracteres.'],
])('criterion 18 - "%s" keeps the edit open with its sentence', async (name, sentence) => {
  show(<CoursesScreen />)
  await edit('Física')
  await rename(name)
  expect((await screen.findByRole('alert')).textContent).toBe(sentence)
  expect(editing()).toHaveLength(1)
  expect(api.updateCourse).not.toHaveBeenCalled()
})

test('criterion 18 - a taken name is a toast and keeps the edit open', async () => {
  show(<CoursesScreen />)
  await edit('Física')
  api.updateCourse.mockReturnValue(refused(409, 'course_name_taken'))
  await rename('Engenharia Civil')
  await waitFor(() =>
    expect(toasts.error).toHaveBeenCalledWith('Já existe um curso com esse nome (course_name_taken).'),
  )
  expect(editing().map((input) => input.value)).toEqual(['Engenharia Civil'])
})

test('criterion 13 - "Salvar" is disabled while the rename is on its way', async () => {
  api.updateCourse.mockReturnValue({ unwrap: () => new Promise(() => {}) })
  show(<CoursesScreen />)
  await edit('Física')
  await rename('Física Médica')
  expect(screen.getByRole('button', { name: 'Salvar' })).toHaveProperty('disabled', true)
})
