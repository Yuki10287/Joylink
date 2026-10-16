import type { Game, Money, AddressInput, Order, OrderSummary } from '../domain/types'
import { orderStatusLabels, OrderStatus } from '../domain/enums'
export function formatMoney(value?: Money | null) { return value === null || value === undefined || value === '' ? '—' : '¥' + Number(value).toFixed(2) }
export function formatPlayers(game: Game) { return game.playerCounts.length ? game.playerCounts.join(' / ') + ' 人' : '人数信息待补充' }
export function formatLanguages(languages: string[]) { return Array.isArray(languages) && languages.length ? languages.join(' / ') : '语言信息待补充' }
export function orderStatusLabel(status: OrderStatus) { return orderStatusLabels[status] || status || '未知状态' }
export function formatOrderDate(value?: string | null) { if (!value) return '—'; const date = new Date(value); return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { timeZone: 'Asia/Shanghai', dateStyle: 'medium', timeStyle: 'short' }) }
export function orderItemsLabel(order: Order) { return order.items.map(item => item.gameName).filter(Boolean).join('、') || '暂无条目' }
export function orderAddressLabel(address: AddressInput | null) { return address ? address.recipientName + ' ' + address.phone + ' · ' + address.addressText : '地址快照暂缺' }
export function rentalSubtotal(dailyRent: Money, days: number): Money {
 const cents = BigInt(dailyRent.replace('.', '')) * BigInt(days)
 return (cents / 100n).toString() + '.' + (cents % 100n).toString().padStart(2, '0')
}
export function paymentSecondsLeft(order: OrderSummary, now: number) { return Math.max(0, Math.ceil((Date.parse(order.paymentDueAt) - now) / 1000)) }
export function formatCountdown(seconds: number) { return Math.floor(seconds / 60).toString().padStart(2, '0') + ':' + (seconds % 60).toString().padStart(2, '0') }
export function orderOverdueDays(order: OrderSummary, now: number) {
 return order.status === OrderStatus.RENTING && order.returnDueAt
  ? Math.max(0, Math.ceil((now - Date.parse(order.returnDueAt)) / 86400000)) : order.overdueDays
}
