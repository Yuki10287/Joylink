import { requestJson } from './http'
import type { CatalogQuery, Category, Game, Id, Page } from '../domain/types'
export function fetchGames(params: CatalogQuery = {}, signal?: AbortSignal) {
 const query = new URLSearchParams()
 Object.entries(params).forEach(([key, value]) => {
  if (Array.isArray(value)) value.forEach(item => query.append(key, String(item)))
  else if (value !== undefined && value !== '') query.set(key, String(value))
 })
 return requestJson<Page<Game>>('/api/games?' + query, { signal })
}
export function fetchGameById(id: Id, signal?: AbortSignal) { return requestJson<Game>('/api/games/' + encodeURIComponent(id), { signal }) }
export function fetchCategories(signal?: AbortSignal) { return requestJson<Category[]>('/api/categories', { signal }) }
