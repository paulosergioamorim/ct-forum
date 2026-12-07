// @vitest-environment node
import { readFileSync } from 'node:fs'
import { expect, test } from 'vitest'
import { findOperationIdProblems } from './specCheck.ts'

test('two operations with the same operationId fail', () => {
  const spec = {
    paths: { '/a': { get: { operationId: 'getMe' } }, '/b': { post: { operationId: 'getMe' } } },
  }
  expect(findOperationIdProblems(spec)).toEqual(['POST /b repeats operationId "getMe" of GET /a'])
})

test('an operation without operationId fails', () => {
  expect(findOperationIdProblems({ paths: { '/a': { get: {} } } })).toEqual(['GET /a has no operationId'])
})

test('the real spec has a unique operationId on every operation', () => {
  const spec = JSON.parse(readFileSync(new URL('../../api/openapi.json', import.meta.url), 'utf8'))
  expect(findOperationIdProblems(spec)).toEqual([])
})
