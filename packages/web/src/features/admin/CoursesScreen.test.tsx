import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { CoursesScreen } from './CoursesScreen'
import { answer, refused, show } from './testing'

const api = vi.hoisted(() => ({ listCourses: vi.fn(), createCourse: vi.fn() }))
const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/api/generated/clients/listCourses', () => ({ listCourses: api.listCourses }))
vi.mock('@/api/generated/clients/createCourse', () => ({ createCourse: api.createCourse }))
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
  expect(grid?.className.split(' ')).not.toContain('grid')
  expect(grid?.lastElementChild).toBe(field().closest('form'))
})
