import { expect, test } from 'vitest'
import { AVATAR_MAX_BYTES, AvatarError, isAvatarType, middleSquare, prepareAvatar } from './avatarImage'

test('the middle square of a wide, a tall and a square image', () => {
  expect(middleSquare(4000, 3000)).toEqual({ x: 500, y: 0, side: 3000 })
  expect(middleSquare(300, 500)).toEqual({ x: 0, y: 100, side: 300 })
  expect(middleSquare(512, 512)).toEqual({ x: 0, y: 0, side: 512 })
})

test('only JPEG, PNG and WebP are photos', () => {
  expect(['image/jpeg', 'image/png', 'image/webp'].every(isAvatarType)).toBe(true)
  expect(['image/gif', 'application/pdf', ''].some(isAvatarType)).toBe(false)
})

test('a file of another type is refused before it is read', async () => {
  await expect(prepareAvatar(new Blob(['x'], { type: 'image/gif' }))).rejects.toMatchObject({ kind: 'type' })
  await expect(prepareAvatar(new Blob(['x'], { type: 'image/gif' }))).rejects.toBeInstanceOf(AvatarError)
})

test('the limit is the 2 MiB of the API', () => {
  expect(AVATAR_MAX_BYTES).toBe(2097152)
})
