import { afterEach, expect, test } from 'vitest'
import { carryToastsInto, TOASTS_LAYER_ID } from './notify'

afterEach(() => {
  document.body.replaceChildren()
})

function page() {
  const origin = document.createElement('div')
  const layer = document.createElement('div')
  layer.id = TOASTS_LAYER_ID
  origin.append(layer)
  const dialog = document.createElement('dialog')
  document.body.append(origin, dialog)
  return { origin, layer, dialog }
}

test('a modal dialog is inert outside itself, so the layer of the toasts lives inside it while it is open', () => {
  const { layer, dialog } = page()
  carryToastsInto(dialog)
  expect(layer.parentElement).toBe(dialog)
})

test('the layer goes back where it was when the dialog lets go of it', () => {
  const { origin, layer, dialog } = page()
  const release = carryToastsInto(dialog)
  release()
  expect(layer.parentElement).toBe(origin)
})

test('with no layer on the page there is nothing to carry and nothing to put back', () => {
  const dialog = document.createElement('dialog')
  document.body.append(dialog)
  expect(() => carryToastsInto(dialog)()).not.toThrow()
})
