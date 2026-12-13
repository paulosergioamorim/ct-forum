import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { CategoriesScreen } from './CategoriesScreen'
import { answer, refused, show } from './testing'

const api = vi.hoisted(() => ({ listCategories: vi.fn(), listCourses: vi.fn(), createCategory: vi.fn() }))
const toasts = vi.hoisted(() => ({ success: vi.fn(), error: vi.fn() }))
vi.mock('@/api/generated/clients/listCategories', () => ({ listCategories: api.listCategories }))
vi.mock('@/api/generated/clients/listCourses', () => ({ listCourses: api.listCourses }))
vi.mock('@/api/generated/clients/createCategory', () => ({ createCategory: api.createCategory }))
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
