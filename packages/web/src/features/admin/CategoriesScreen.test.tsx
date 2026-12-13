import { act, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { CategoriesScreen } from './CategoriesScreen'
import { answer, refused, show } from './testing'

const api = vi.hoisted(() => ({
  listCategories: vi.fn(),
  listCourses: vi.fn(),
  createCategory: vi.fn(),
  updateCategory: vi.fn(),
}))
const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/api/generated/clients/listCategories', () => ({ listCategories: api.listCategories }))
vi.mock('@/api/generated/clients/listCourses', () => ({ listCourses: api.listCourses }))
vi.mock('@/api/generated/clients/createCategory', () => ({ createCategory: api.createCategory }))
vi.mock('@/api/generated/clients/updateCategory', () => ({ updateCategory: api.updateCategory }))
vi.mock('@/lib/notify', () => ({ notify: toasts }))

const ELETRICA = { id: '0192f3a0-7b5e-7c11-9a42-000000000001', name: 'Engenharia Elétrica' }
const FISICA = { id: '0192f3a0-7b5e-7c11-9a42-000000000002', name: 'Física' }

const category = (id: string, name: string, slug: string, allowedCourseIds: string[] = []) => ({
  id,
  name,
  slug,
  description: '',
  allowedCourseIds,
})
const CANTINA = category('c1', 'Cantina', 'cantina')
const LAB = category('c2', 'Laboratório de Física', 'lab-fisica', [FISICA.id, ELETRICA.id])

beforeEach(() => {
  vi.resetAllMocks()
  api.listCourses.mockReturnValue(answer([ELETRICA, FISICA]))
  api.listCategories.mockReturnValue(answer([CANTINA, LAB]))
})

const form = async () => {
  const button = await screen.findByRole('button', { name: 'Criar categoria' })
  return within(button.closest('form') as HTMLFormElement)
}
const field = async (label: string) => (await form()).getByLabelText(label) as HTMLInputElement
const chip = async (name: string) => (await form()).getByRole('button', { name })

async function fill(name: string, slug: string) {
  await userEvent.type(await field('Nome (3 a 60)'), name)
  await userEvent.type(await field('Slug (minúsculas e hífens)'), slug)
}

const send = async () => userEvent.click((await form()).getByRole('button', { name: 'Criar categoria' }))

test('criterion 19 - each category shows its name, slug and access, in the order of the API', async () => {
  show(<CategoriesScreen />)
  await screen.findByText('Cantina')
  expect(screen.getAllByRole('listitem').map((item) => item.textContent)).toEqual([
    expect.stringMatching(/^CantinacantinaAberta a todos os cursos/),
    expect.stringMatching(/^Laboratório de Físicalab-fisicaSó Engenharia Elétrica e Física/),
  ])
})

test('criterion 21 - a created category clears the form, is listed and says "Categoria criada"', async () => {
  const created = category('c3', 'Cálculo', 'calculo', [FISICA.id])
  show(<CategoriesScreen />)
  await fill(' Cálculo ', 'calculo')
  await userEvent.type(await field('Descrição'), ' Limites ')
  await userEvent.click(await chip('Física'))
  api.createCategory.mockReturnValue(answer(created))
  api.listCategories.mockReturnValue(answer([CANTINA, LAB, created]))
  await send()
  expect(await screen.findByText('calculo')).toBeTruthy()
  expect(api.createCategory.mock.calls[0]?.[0]).toMatchObject({
    body: { name: 'Cálculo', slug: 'calculo', description: 'Limites', allowedCourseIds: [FISICA.id] },
  })
  expect((await field('Nome (3 a 60)')).value).toBe('')
  expect((await field('Slug (minúsculas e hífens)')).value).toBe('')
  expect((await field('Descrição')).value).toBe('')
  expect((await chip('Física')).getAttribute('aria-pressed')).toBe('false')
  expect(toasts.success).toHaveBeenCalledWith('Categoria criada')
})

test('criterion 22 - one chip per course in the order of the API, on and off; none on creates it open', async () => {
  show(<CategoriesScreen />)
  const chips = (await form()).getAllByRole('button', { pressed: false })
  expect(chips.map((c) => c.textContent)).toEqual(['Engenharia Elétrica', 'Física'])
  await userEvent.click(await chip('Física'))
  expect((await chip('Física')).getAttribute('aria-pressed')).toBe('true')
  await userEvent.click(await chip('Física'))
  expect((await chip('Física')).getAttribute('aria-pressed')).toBe('false')
  api.createCategory.mockReturnValue(answer(CANTINA))
  await fill('Cálculo', 'calculo')
  await send()
  await waitFor(() => expect(api.createCategory).toHaveBeenCalled())
  expect(api.createCategory.mock.calls[0]?.[0].body.allowedCourseIds).toEqual([])
})

test('criteria 23-24 - a refused name and slug stay under their fields and nothing is sent', async () => {
  show(<CategoriesScreen />)
  await fill('ab', 'Lab')
  await send()
  await waitFor(() =>
    expect(screen.getAllByRole('alert').map((alert) => alert.textContent)).toEqual([
      'O nome precisa de 3 a 60 caracteres.',
      'Slug: 3 a 60, minúsculas, números e hífens (ex.: lab-fisica).',
    ]),
  )
  expect(api.createCategory).not.toHaveBeenCalled()
})

test.each(['category_name_taken', 'category_slug_taken'])(
  'criterion 26 - %s is a toast with that code and keeps what was typed',
  async (code) => {
    show(<CategoriesScreen />)
    api.createCategory.mockReturnValue(refused(409, code))
    await fill('Cantina', 'cantina')
    await send()
    await waitFor(() =>
      expect(toasts.error).toHaveBeenCalledWith(`Já existe uma categoria com esse nome ou slug (${code}).`),
    )
    expect((await field('Nome (3 a 60)')).value).toBe('Cantina')
    expect((await field('Slug (minúsculas e hífens)')).value).toBe('cantina')
  },
)

test('criterion 27 - no category says "Nenhuma categoria" and keeps the form', async () => {
  api.listCategories.mockReturnValue(answer([]))
  show(<CategoriesScreen />)
  expect(await screen.findByText('Nenhuma categoria')).toBeTruthy()
  expect(await form()).toBeTruthy()
})

async function edit(name: string) {
  await userEvent.click(await screen.findByRole('button', { name: `Editar ${name}` }))
}

/** The form of the card being edited: the one with "Salvar". */
const editor = () => {
  const button = screen.getByRole('button', { name: 'Salvar' })
  return within(button.closest('form') as HTMLFormElement)
}
const input = (label: string) => editor().getByLabelText(label) as HTMLInputElement
const save = () => userEvent.click(editor().getByRole('button', { name: 'Salvar' }))

test('criterion 28 - "Editar" opens the form filled, the slug read only, closing the other one', async () => {
  api.listCategories.mockReturnValue(answer([CANTINA, { ...LAB, description: 'Bancadas' }]))
  show(<CategoriesScreen />)
  await edit('Cantina')
  await edit('Laboratório de Física')
  expect(screen.getAllByRole('button', { name: 'Salvar' })).toHaveLength(1)
  expect(input('Nome (3 a 60)').value).toBe('Laboratório de Física')
  expect(input('Descrição').value).toBe('Bancadas')
  expect(input('Slug (não muda)').value).toBe('lab-fisica')
  expect(input('Slug (não muda)').readOnly).toBe(true)
  const on = editor().getAllByRole('button', { pressed: true })
  expect(on.map((chip) => chip.textContent)).toEqual(['Engenharia Elétrica', 'Física'])
  expect(api.updateCategory).not.toHaveBeenCalled()
})

test('criterion 29 - all chips off and no description send [] and "", close and say "Categoria salva"', async () => {
  api.listCategories.mockReturnValue(answer([{ ...LAB, description: 'Bancadas' }]))
  show(<CategoriesScreen />)
  await edit('Laboratório de Física')
  await userEvent.click(editor().getByRole('button', { name: 'Física' }))
  await userEvent.click(editor().getByRole('button', { name: 'Engenharia Elétrica' }))
  await userEvent.clear(input('Descrição'))
  api.updateCategory.mockReturnValue(answer({ ...LAB, allowedCourseIds: [] }))
  api.listCategories.mockReturnValue(answer([{ ...LAB, allowedCourseIds: [] }]))
  await save()
  expect(await screen.findByText('Aberta a todos os cursos')).toBeTruthy()
  expect(api.updateCategory.mock.calls[0]?.[0]).toMatchObject({
    path: { id: LAB.id },
    body: { name: 'Laboratório de Física', description: '', allowedCourseIds: [] },
  })
  expect(api.updateCategory.mock.calls[0]?.[0].body).not.toHaveProperty('slug')
  expect(screen.queryByRole('button', { name: 'Salvar' })).toBeNull()
  expect(toasts.success).toHaveBeenCalledWith('Categoria salva')
})

test('criterion 30 - "Cancelar" closes without sending', async () => {
  show(<CategoriesScreen />)
  await edit('Cantina')
  await userEvent.type(input('Nome (3 a 60)'), ' central')
  await userEvent.click(editor().getByRole('button', { name: 'Cancelar' }))
  expect(screen.queryByRole('button', { name: 'Salvar' })).toBeNull()
  expect(screen.getByText('Cantina')).toBeTruthy()
  expect(api.updateCategory).not.toHaveBeenCalled()
})

test('criterion 31 - an invalid name and description keep the edit open with their sentences', async () => {
  show(<CategoriesScreen />)
  await edit('Cantina')
  await userEvent.clear(input('Nome (3 a 60)'))
  await userEvent.click(input('Descrição'))
  await userEvent.paste('x'.repeat(301))
  await save()
  await waitFor(() =>
    expect(screen.getAllByRole('alert').map((alert) => alert.textContent)).toEqual([
      'O nome precisa de 3 a 60 caracteres.',
      'A descrição tem no máximo 300 caracteres.',
    ]),
  )
  expect(api.updateCategory).not.toHaveBeenCalled()
})

test('criterion 31 - a taken name is a toast and keeps the edit open', async () => {
  show(<CategoriesScreen />)
  await edit('Cantina')
  api.updateCategory.mockReturnValue(refused(409, 'category_name_taken'))
  await save()
  await waitFor(() =>
    expect(toasts.error).toHaveBeenCalledWith(
      'Já existe uma categoria com esse nome ou slug (category_name_taken).',
    ),
  )
  expect(input('Nome (3 a 60)').value).toBe('Cantina')
})

const never = { unwrap: () => new Promise(() => {}) }

test('criterion 13 - "Criar categoria" is disabled while the creation is on its way', async () => {
  api.createCategory.mockReturnValue(never)
  show(<CategoriesScreen />)
  await fill('Cálculo', 'calculo')
  await send()
  expect((await form()).getByRole('button', { name: 'Criar categoria' })).toHaveProperty('disabled', true)
})

test('criterion 13 - "Salvar" is disabled while the edit is on its way', async () => {
  api.updateCategory.mockReturnValue(never)
  show(<CategoriesScreen />)
  await edit('Cantina')
  await save()
  expect(editor().getByRole('button', { name: 'Salvar' })).toHaveProperty('disabled', true)
})

test('criterion 14 - the categories are two columns only from 1024 px, the form last', async () => {
  show(<CategoriesScreen />)
  const creation = (await screen.findByRole('button', { name: 'Criar categoria' })).closest('form')
  const grid = creation?.parentElement
  expect(grid?.className.split(' ')).toContain('lg:grid-cols-[minmax(0,1fr)_18rem]')
  expect(grid?.className).not.toMatch(/(^| )((sm|md):)?grid/)
  expect(grid?.lastElementChild).toBe(creation)
})

test('a re-read of the courses that fails keeps the form and what was typed', async () => {
  const client = show(<CategoriesScreen />)
  await fill('Cálculo', 'calculo')
  api.listCourses.mockReturnValue(refused(500, 'internal_error'))
  await act(() => client.invalidateQueries({ queryKey: [{ url: '/api/v1/courses' }] }))
  expect((await field('Nome (3 a 60)')).value).toBe('Cálculo')
})
