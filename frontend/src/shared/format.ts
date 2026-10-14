import type { Game, Money, OrderAddress, Order } from '../domain/types'
import { orderStatusLabels, type OrderStatus } from '../domain/enums'
export function formatMoney(value?: Money | null) { return value === null || value === undefined || value === '' ? '—' : '¥' + Number(value).toFixed(2) }
export function formatPlayers(game: Game) { if (!game.minPlayers && !game.maxPlayers) return '人数信息待补充'; return game.minPlayers === game.maxPlayers ? game.minPlayers + ' 人' : game.minPlayers + '–' + game.maxPlayers + ' 人' }
export function formatLanguages(languages: string[]) { return Array.isArray(languages) && languages.length ? languages.join(' / ') : '语言信息待补充' }
export function orderStatusLabel(status: OrderStatus) { return orderStatusLabels[status] || status || '未知状态' }
export function formatOrderDate(value?: string | null) { if (!value) return '创建时间待补充'; const date = new Date(value); return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }) }
export function orderItemsLabel(order: Order) { return order.items.map(item => item.gameName).filter(Boolean).join('、') || '暂无条目' }
export function orderAddressLabel(address: OrderAddress | null) { return address ? (address.receiverName + ' ' + address.phone + ' · ' + address.province + ' ' + address.city + ' ' + address.district + ' ' + address.detail).trim() : '地址快照暂缺' }
