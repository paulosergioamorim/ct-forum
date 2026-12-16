import { expect, test } from 'vitest'
import { enterDelay } from './motion'

test('criterion 17 - the first eight items enter one after the other and none waits more than 240 ms', () => {
  const delays = Array.from({ length: 20 }, (_, index) => enterDelay(index))
  expect(delays[0]).toBe(0)
  expect(new Set(delays).size).toBe(8)
  expect(delays[7]).toBeGreaterThan(delays[6] ?? 0)
  expect(delays[19]).toBe(delays[7])
  expect(Math.max(...delays)).toBeLessThanOrEqual(0.24)
})
