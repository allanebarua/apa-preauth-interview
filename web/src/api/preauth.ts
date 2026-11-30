import { api, requestWithStatus } from './http'
import type { components } from './schema'

export type PreauthRequest = components['schemas']['PreauthRequestResponse']
export type PreauthStatus = PreauthRequest['status']

export const PREAUTH_STATUSES: readonly PreauthStatus[] = ['PENDING', 'APPROVED', 'DECLINED']

/**
 * Submit body. The generated type requires a cost; the form sends null for a blank field on
 * purpose, so the server's validation reports it alongside any other field errors.
 */
export type SubmitPreauthRequest = Omit<
  components['schemas']['SubmitPreauthRequest'],
  'estimatedCost'
> & { estimatedCost: number | null }

/** `created` is false when this hospital already sent the reference (HTTP 200): the stored request, unchanged. */
export interface SubmitResult {
  request: PreauthRequest
  created: boolean
}

const BASE = '/api/preauth-requests'

export function listPreauthRequests(
  status: PreauthStatus | undefined,
  signal?: AbortSignal,
): Promise<PreauthRequest[]> {
  const query = status ? `?${new URLSearchParams({ status })}` : ''
  return api.get<PreauthRequest[]>(`${BASE}${query}`, signal)
}

export function getPreauthRequest(id: number, signal?: AbortSignal): Promise<PreauthRequest> {
  return api.get<PreauthRequest>(`${BASE}/${id}`, signal)
}

export async function submitPreauthRequest(
  body: SubmitPreauthRequest,
  signal?: AbortSignal,
): Promise<SubmitResult> {
  const { status, data } = await requestWithStatus<PreauthRequest>(BASE, {
    method: 'POST',
    body,
    signal,
  })
  return { request: data, created: status === 201 }
}

export function approvePreauthRequest(id: number, signal?: AbortSignal): Promise<PreauthRequest> {
  return api.post<PreauthRequest>(`${BASE}/${id}/approve`, undefined, signal)
}

export function declinePreauthRequest(
  id: number,
  reason: string,
  signal?: AbortSignal,
): Promise<PreauthRequest> {
  return api.post<PreauthRequest>(`${BASE}/${id}/decline`, { reason }, signal)
}
