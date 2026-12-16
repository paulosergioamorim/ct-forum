import { expect, test } from 'vitest'
import { isPreviewable } from './previewable'

test('criterion 4 - JPEG, PNG and WebP are shown as a picture', () => {
  expect(['image/jpeg', 'image/png', 'image/webp'].every(isPreviewable)).toBe(true)
})

test('criterion 6 - a PDF, a video and a GIF stay a link', () => {
  expect(['application/pdf', 'video/mp4', 'image/gif'].some(isPreviewable)).toBe(false)
})
