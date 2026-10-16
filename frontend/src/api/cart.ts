import { requestJson } from './http'
import type { Cart, Id } from '../domain/types'
export function fetchCart(signal?: AbortSignal) { return requestJson<Cart>('/api/cart', { signal }) }
export function updateCart(rentalDays: number, signal?: AbortSignal) { return requestJson<Cart>('/api/cart/rental-days', { method: 'PUT', body: { rentalDays }, signal }) }
export function addCartItem(gameId: Id, signal?: AbortSignal) { return requestJson<Cart>('/api/cart/items/' + encodeURIComponent(gameId), { method: 'PUT', signal }) }
export function removeCartItem(gameId: Id, signal?: AbortSignal) { return requestJson<Cart>('/api/cart/items/' + encodeURIComponent(gameId), { method: 'DELETE', signal }) }
