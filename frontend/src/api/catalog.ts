import { requestJson } from './http'
import type { CatalogQuery, Game, Id, Page } from '../domain/types'
export function fetchGames(params: CatalogQuery = {}, signal?: AbortSignal) {
 const query = new URLSearchParams()
 Object.entries(params).forEach(([key, value]) => { if (value !== undefined && value !== '') query.set(key, String(value)) })
 return requestJson<Page<Game>>('/api/catalog/games?' + query, { signal })
}
export function fetchGameById(id: Id, signal?: AbortSignal) { return requestJson<Game>('/api/catalog/games/' + encodeURIComponent(id), { signal }) }
