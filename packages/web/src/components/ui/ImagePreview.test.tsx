import { fireEvent, render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { ImagePreview } from './ImagePreview'

vi.mock('@/lib/notify', () => ({
  notify: { success: vi.fn(), error: vi.fn() },
  carryToastsInto: () => () => {},
}))

beforeEach(() => {
  // jsdom has no modal dialog; Escape in a browser fires `cancel`, which the test does by hand.
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '')
  }
})

function renderPreview(altText: string | null) {
  return render(
    <ImagePreview fileName="grim.png" sizeLabel="106 KB" url="https://s/grim" altText={altText} />,
  )
}

test('criterion 4 - the picture carries the description as its alt', () => {
  renderPreview('Gráfico de limites')
  expect(screen.getByRole('img', { name: 'Gráfico de limites' }).getAttribute('src')).toBe('https://s/grim')
})

test('criterion 5 - without a description the picture is decorative and the caption says so', () => {
  const { container } = renderPreview(null)
  expect(container.querySelector('img')?.getAttribute('alt')).toBe('')
  expect(screen.getByText('sem descrição')).toBeTruthy()
  expect(screen.getByRole('link', { name: /grim\.png/ }).textContent).toContain('106 KB')
})

test('criterion 13 - the thumbnail is a button that names what it enlarges', () => {
  renderPreview('Gráfico de limites')
  const button = screen.getByRole('button', { name: 'Ampliar imagem: Gráfico de limites' })
  expect(button.getAttribute('aria-haspopup')).toBe('dialog')
})

test('criterion 13 - without a description the button names the file', () => {
  renderPreview(null)
  expect(screen.getByRole('button', { name: 'Ampliar imagem: grim.png' })).toBeTruthy()
})

test('criterion 11 - the button opens a dialog with the picture and its description', async () => {
  renderPreview('Gráfico de limites')
  await userEvent.click(screen.getByRole('button', { name: /Ampliar imagem/ }))
  const dialog = await screen.findByRole('dialog', { name: 'Imagem: Gráfico de limites' })
  expect(dialog.querySelector('img')?.getAttribute('alt')).toBe('Gráfico de limites')
  const description = screen.getByText('Gráfico de limites', { selector: 'p' })
  const picture = dialog.querySelector('img') as HTMLImageElement
  expect(picture.compareDocumentPosition(description) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
})

test('criterion 12 - "Fechar" closes the dialog and the focus goes back to the thumbnail', async () => {
  renderPreview('Gráfico de limites')
  const opener = screen.getByRole('button', { name: /Ampliar imagem/ })
  await userEvent.click(opener)
  await userEvent.click(await screen.findByRole('button', { name: 'Fechar' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  await waitFor(() => expect(document.activeElement).toBe(opener))
})

test('criterion 12 - Escape closes the dialog', async () => {
  renderPreview('Gráfico de limites')
  await userEvent.click(screen.getByRole('button', { name: /Ampliar imagem/ }))
  fireEvent(await screen.findByRole('dialog'), new Event('cancel', { cancelable: true }))
  await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
})

test('criterion 7 - a picture that fails to load says so and keeps the link', () => {
  const { container } = renderPreview('Gráfico de limites')
  fireEvent.error(container.querySelector('img') as HTMLImageElement)
  expect(screen.getByText('Não foi possível carregar a imagem')).toBeTruthy()
  expect(screen.queryByRole('button', { name: /Ampliar imagem/ })).toBeNull()
  expect(screen.getByRole('link', { name: /grim\.png/ }).getAttribute('href')).toBe('https://s/grim')
})
