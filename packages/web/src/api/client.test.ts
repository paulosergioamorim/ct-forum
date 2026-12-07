import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { getMe } from '@/api/generated/clients/getMe'
import { toProblem } from '@/lib/problem'
import { configureClient } from './client'

const fetchMock = vi.fn<typeof fetch>()
const restartLogin = vi.fn()

beforeEach(() => {
  window.sessionStorage.clear()
  vi.stubGlobal('fetch', fetchMock)
  configureClient({ accessToken: async () => 'tok', restartLogin })
})
afterEach(() => {
  fetchMock.mockReset()
  restartLogin.mockReset()
  vi.unstubAllGlobals()
})

function answer(status: number, body: unknown, contentType = 'application/problem+json') {
  fetchMock.mockResolvedValue(
    new Response(typeof body === 'string' ? body : JSON.stringify(body), {
      status,
      headers: { 'Content-Type': contentType },
    }),
  )
}

async function failure() {
  try {
    await getMe()
  } catch (error) {
    return error
  }
  throw new Error('the call should have failed')
}

test('criterion 10 - the client calls the backend URL of the environment, not the origin of the page', async () => {
  answer(200, {}, 'application/json')
  await getMe()
  const request = fetchMock.mock.calls[0]?.[0] as Request
  expect(new URL(request.url).origin).toBe('http://api.test')
  expect(window.location.origin).not.toBe('http://api.test')
})

test('a call carries the access token as a Bearer header', async () => {
  answer(200, { id: 'a', nickname: 'student', roles: [], banned: false, courseId: null }, 'application/json')
  await getMe()
  const request = fetchMock.mock.calls[0]?.[0] as Request
  expect(request.headers.get('Authorization')).toBe('Bearer tok')
  expect(new URL(request.url).pathname).toBe('/api/v1/me')
})

test('a 400 validation_failed keeps its list of errors', async () => {
  const body = {
    status: 400,
    title: 'Bad Request',
    code: 'validation_failed',
    detail: 'Invalid',
    errors: [{ field: 'title', detail: 'must not be blank' }],
  }
  answer(400, body)
  expect(toProblem(await failure())).toMatchObject(body)
})

test('a 502 that is not JSON becomes code unknown with status 502', async () => {
  answer(502, '<html>Bad gateway</html>', 'text/html')
  expect(toProblem(await failure())).toMatchObject({ status: 502, code: 'unknown' })
})

test('no answer at all becomes a connection problem', async () => {
  fetchMock.mockRejectedValue(new TypeError('Failed to fetch'))
  expect(toProblem(await failure())).toMatchObject({ status: 0, detail: 'Sem conexão com o servidor.' })
})

test('a 401 restarts the login once; a second 401 is left to the page', async () => {
  answer(401, { status: 401, title: 'Unauthorized', code: 'unauthenticated', detail: 'no' })
  await failure()
  expect(restartLogin).toHaveBeenCalledTimes(1)
  await failure()
  expect(restartLogin).toHaveBeenCalledTimes(1)
})
