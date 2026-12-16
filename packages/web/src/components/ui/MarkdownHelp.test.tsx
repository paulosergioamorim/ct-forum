import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, expect, test, vi } from 'vitest'
import { MarkdownHelp } from './MarkdownHelp'

vi.mock('@/lib/notify', () => ({
  notify: { success: vi.fn(), error: vi.fn() },
  carryToastsInto: () => () => {},
}))

beforeEach(() => {
  // jsdom has no modal dialog
  HTMLDialogElement.prototype.showModal = function showModal() {
    this.setAttribute('open', '')
  }
})

const opener = () => screen.getByRole('button', { name: 'Como usar Markdown' })

test('the "?" button announces a dialog and opens it', async () => {
  render(<MarkdownHelp />)
  expect(opener().getAttribute('aria-haspopup')).toBe('dialog')
  await userEvent.click(opener())
  expect(await screen.findByRole('dialog', { name: 'Como usar Markdown' })).toBeTruthy()
})

test('each example shows what is written and how it looks', async () => {
  render(<MarkdownHelp />)
  await userEvent.click(opener())
  const dialog = await screen.findByRole('dialog')
  expect(dialog.querySelector('strong')?.textContent).toBe('negrito')
  expect(dialog.querySelector('table')).toBeTruthy()
  expect(dialog.textContent).toContain('**negrito**')
  expect(dialog.querySelector('a')?.getAttribute('href')).toBe('https://exemplo.com')
})

test('"Fechar" closes the dialog and the focus goes back to the "?"', async () => {
  render(<MarkdownHelp />)
  await userEvent.click(opener())
  await userEvent.click(await screen.findByRole('button', { name: 'Fechar' }))
  await waitFor(() => expect(screen.queryByRole('dialog')).toBeNull())
  await waitFor(() => expect(document.activeElement).toBe(opener()))
})
