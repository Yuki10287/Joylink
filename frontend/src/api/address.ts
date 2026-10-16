import { requestJson } from './http'
import type { Address, AddressInput, Id } from '../domain/types'
const path = '/api/account/addresses'
export function fetchAddresses(signal?: AbortSignal) { return requestJson<Address[]>(path, { signal }) }
export function createAddress(payload: AddressInput, signal?: AbortSignal) { return requestJson<Address>(path, { method: 'POST', body: payload, signal }) }
export function updateAddress(id: Id, payload: AddressInput, signal?: AbortSignal) { return requestJson<Address>(path + '/' + encodeURIComponent(id), { method: 'PUT', body: payload, signal }) }
export function deleteAddress(id: Id, signal?: AbortSignal) { return requestJson<null>(path + '/' + encodeURIComponent(id), { method: 'DELETE', signal }) }
export function setDefaultAddress(id: Id, signal?: AbortSignal) { return requestJson<Address>(path + '/' + encodeURIComponent(id) + '/default', { method: 'PUT', signal }) }
