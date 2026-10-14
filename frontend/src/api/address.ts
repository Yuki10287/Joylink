import { requestJson } from './http'
import type { Address, AddressInput, Id } from '../domain/types'
export function fetchAddresses(signal?: AbortSignal) { return requestJson<Address[]>('/api/addresses', { signal }) }
export function createAddress(payload: AddressInput, signal?: AbortSignal) { return requestJson<Address>('/api/addresses', { method: 'POST', body: payload, signal }) }
export function updateAddress(id: Id, payload: AddressInput, signal?: AbortSignal) { return requestJson<Address>('/api/addresses/' + encodeURIComponent(id), { method: 'PUT', body: payload, signal }) }
export function setDefaultAddress(id: Id, signal?: AbortSignal) { return requestJson<Address>('/api/addresses/' + encodeURIComponent(id) + '/default', { method: 'PUT', signal }) }
export function deleteAddress(id: Id, signal?: AbortSignal) { return requestJson<void>('/api/addresses/' + encodeURIComponent(id), { method: 'DELETE', signal }) }
