import { expect, test } from 'vitest'
import { ResponseError } from '../api/client'
import { MetadataError } from './metadataStrip'
import { admit, badgeOf, contentTypeOf, formatFileSize, PUT_FAILED, uploadFailure } from './uploadQueue'

const img = (n = 0) => ({ type: 'image/png', n })
const vid = (n = 0) => ({ type: 'video/mp4', n })

test('criterion 19 - a pick with more files than free places lists the first ones that fit', () => {
  const listed = [img(), img(), img()]
  const { accepted } = admit(listed, [img(1), img(2), img(3)])
  expect(accepted.map((f) => f.n)).toEqual([1, 2])
  expect(admit([img(), img(), img(), img(), img()], [img(1)]).accepted).toEqual([])
})

test('criterion 20 - a second video is refused, listed or in the same pick', () => {
  expect(admit([vid()], [vid(1), img(2)])).toEqual({ accepted: [img(2)], videoRefused: true })
  const same = admit([], [vid(1), vid(2), img(3)])
  expect(same.accepted.map((f) => f.n)).toEqual([1, 3])
  expect(same.videoRefused).toBe(true)
  expect(admit([], [vid(1), img(2)]).videoRefused).toBe(false)
})

test('criterion 20 - a refused video does not take a place', () => {
  const { accepted } = admit([vid(), img(), img(), img()], [vid(1), img(2)])
  expect(accepted.map((f) => f.n)).toEqual([2])
})

test('criterion 15 - sizes read "1,2 MB" and "48 MB"', () => {
  expect(formatFileSize(1_258_291)).toBe('1,2 MB')
  expect(formatFileSize(48 * 1024 * 1024)).toBe('48 MB')
  expect(formatFileSize(2 * 1024 * 1024)).toBe('2 MB')
  expect(formatFileSize(512 * 1024)).toBe('512 KB')
  expect(formatFileSize(900)).toBe('900 B')
})

test('criterion 15 - the badge of each state', () => {
  expect(badgeOf({ state: 'uploading', pct: 0 })).toBe('enviando 0%')
  expect(badgeOf({ state: 'uploading', pct: 62 })).toBe('enviando 62%')
  expect(badgeOf({ state: 'ready', pct: 100 })).toBe('enviado')
  expect(badgeOf({ state: 'error', pct: 10 })).toBe('erro')
})

function refused(status: number, code: string) {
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

test('criterion 17 - each refusal has its sentence', () => {
  expect(uploadFailure(refused(422, 'attachment_type_not_allowed'))).toBe(
    'Tipo de arquivo não permitido (attachment_type_not_allowed).',
  )
  expect(uploadFailure(refused(422, 'attachment_too_large'))).toBe(
    'Arquivo grande demais para o seu tipo (attachment_too_large).',
  )
  expect(uploadFailure(refused(422, 'attachment_quota_exceeded'))).toBe(
    'Você atingiu o limite de armazenamento (attachment_quota_exceeded).',
  )
  expect(uploadFailure(refused(422, 'attachment_content_mismatch'))).toBe(
    'O arquivo não é do tipo informado (attachment_content_mismatch).',
  )
  expect(uploadFailure(refused(409, 'attachment_not_uploaded'))).toBe(
    'O envio não terminou (attachment_not_uploaded).',
  )
  expect(uploadFailure(refused(429, 'rate_limited'))).toBe(
    'Muitos envios em pouco tempo. Tente de novo em instantes.',
  )
})

test('criterion 17 - a failed PUT or a lost connection gets the generic sentence', () => {
  expect(uploadFailure(new Error('put 403'))).toBe(PUT_FAILED)
  expect(uploadFailure(refused(500, 'boom'))).toBe(PUT_FAILED)
})

test('assumption - a file the browser cannot name goes as octet-stream', () => {
  expect(contentTypeOf({ type: '' })).toBe('application/octet-stream')
  expect(contentTypeOf({ type: 'image/png' })).toBe('image/png')
})

test('criterion 28 - an unreadable image gets its own sentence', () => {
  expect(uploadFailure(new MetadataError('cut'))).toBe(
    'Não foi possível ler a imagem para remover a localização.',
  )
})
