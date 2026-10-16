import { requestJson } from './http'
import type { Category, Game, Id, Page } from '../domain/types'

export interface AdminGame extends Game {
  totalStock: number
  occupiedStock: number
}
export type GameInput = Pick<
  Game,
  | 'categoryId'
  | 'name'
  | 'coverUrl'
  | 'description'
  | 'languages'
  | 'minPlayers'
  | 'maxPlayers'
  | 'dailyRent'
  | 'deposit'
  | 'published'
>
export function fetchAdminGames(page: number, name: string, signal?: AbortSignal) {
  return requestJson<Page<AdminGame>>(
    '/api/admin/games?' + new URLSearchParams({ page: String(page), pageSize: '10', name }),
    { signal },
  )
}
export function fetchAdminCategories(signal?: AbortSignal) {
  return requestJson<Category[]>('/api/admin/categories', { signal })
}
export function saveCategory(id: Id | null, input: Pick<Category, 'name' | 'enabled'>, signal?: AbortSignal) {
  return requestJson<Category>('/api/admin/categories' + (id ? '/' + encodeURIComponent(id) : ''), {
    method: id ? 'PUT' : 'POST',
    body: input,
    signal,
  })
}
export function deleteCategory(id: Id, signal?: AbortSignal) {
  return requestJson<null>('/api/admin/categories/' + encodeURIComponent(id), { method: 'DELETE', signal })
}
export function updateGameStock(id: Id, totalStock: number, signal?: AbortSignal) {
  return requestJson<AdminGame>('/api/admin/games/' + encodeURIComponent(id) + '/stock', {
    method: 'PUT',
    body: { totalStock },
    signal,
  })
}
export function saveGame(id: Id | null, input: GameInput & { totalStock?: number }, signal?: AbortSignal) {
  return requestJson<AdminGame>('/api/admin/games' + (id ? '/' + encodeURIComponent(id) : ''), {
    method: id ? 'PUT' : 'POST',
    body: input,
    signal,
  })
}
export function uploadCover(file: File, signal?: AbortSignal) {
  const data = new FormData()
  data.append('file', file)
  return requestJson<{ coverUrl: string }>('/api/admin/game-covers', { method: 'POST', body: data, signal })
}
