import { afterEach, describe, expect, it, vi } from 'vitest'
import { ApiError } from './http'
import {
  approvePreauthRequest,
  declinePreauthRequest,
  listPreauthRequests,
  submitPreauthRequest,
} from './preauth'

function mockFetch(status: number, body: unknown) {
  const fetchMock = vi.fn().mockImplementation(
    async () =>
      new Response(JSON.stringify(body), {
        status,
        headers: { 'Content-Type': 'application/json' },
      }),
  )
  vi.stubGlobal('fetch', fetchMock)
  return fetchMock
}

const submitBody = {
  hospitalPreauthReference: 'KNH-1',
  memberNumber: 'APA-1',
  hospitalName: 'Kenyatta National Hospital',
  procedure: 'Knee arthroscopy',
  estimatedCost: 185_000,
}

afterEach(() => {
  vi.unstubAllGlobals()
})

describe('preauth API', () => {
  it('reports a new request on 201 and an existing one on 200', async () => {
    mockFetch(201, { id: 7 })
    expect(await submitPreauthRequest(submitBody)).toMatchObject({
      created: true,
      request: { id: 7 },
    })

    mockFetch(200, { id: 7 })
    expect(await submitPreauthRequest(submitBody)).toMatchObject({ created: false })
  })

  it('posts the submit body as JSON', async () => {
    const fetchMock = mockFetch(201, { id: 1 })

    await submitPreauthRequest(submitBody)

    const [url, init] = fetchMock.mock.calls[0]!
    expect(url).toBe('/api/preauth-requests')
    expect(init.method).toBe('POST')
    expect(JSON.parse(init.body)).toEqual(submitBody)
  })

  it('sends the status filter as a query parameter and passes the signal through', async () => {
    const fetchMock = mockFetch(200, [])
    const controller = new AbortController()

    await listPreauthRequests('PENDING', controller.signal)
    await listPreauthRequests(undefined)

    expect(fetchMock.mock.calls[0]![0]).toBe('/api/preauth-requests?status=PENDING')
    expect(fetchMock.mock.calls[0]![1].signal).toBe(controller.signal)
    expect(fetchMock.mock.calls[1]![0]).toBe('/api/preauth-requests')
  })

  it('approves without a body and declines with a reason', async () => {
    const fetchMock = mockFetch(200, { id: 3 })

    await approvePreauthRequest(3)
    await declinePreauthRequest(3, 'Not covered')

    expect(fetchMock.mock.calls[0]![0]).toBe('/api/preauth-requests/3/approve')
    expect(fetchMock.mock.calls[0]![1].body).toBeUndefined()
    expect(fetchMock.mock.calls[1]![0]).toBe('/api/preauth-requests/3/decline')
    expect(JSON.parse(fetchMock.mock.calls[1]![1].body)).toEqual({ reason: 'Not covered' })
  })

  it('surfaces a 409 as an ApiError', async () => {
    mockFetch(409, { status: 409, detail: "Request is already APPROVED and can't change" })

    const error = await approvePreauthRequest(3).catch((e: unknown) => e)

    expect(error).toBeInstanceOf(ApiError)
    expect((error as ApiError).status).toBe(409)
  })
})
