import type { Game, Money, AddressInput, Order, OrderSummary } from '../domain/types'
import { orderStatusLabels, OrderStatus } from '../domain/enums'
export function formatMoney(value?: Money | null) { return value === null || value === undefined || value === '' ? '—' : '¥' + Number(value).toFixed(2) }
export function formatPlayers(game: Pick<Game, 'minPlayers' | 'maxPlayers'>) {
 return game.minPlayers === game.maxPlayers ? `${game.minPlayers} 人` : `${game.minPlayers}–${game.maxPlayers} 人`
}
export const languageNames: Record<string, string> = {
  'zh-CN': '简体中文',
  'zh-TW': '繁体中文',
  'en-US': '英语',
  'ja-JP': '日语',
  'ko-KR': '韩语',
  'fr-FR': '法语',
  'it-IT': '意大利语',
  'de-DE': '德语',
  'es-ES': '西班牙语',
  'nl-NL': '荷兰语',
  'pt-PT': '葡萄牙语',
  'ru-RU': '俄语',
  'th-TH': '泰语',
  'pl-PL': '波兰语',
}
export function formatLanguages(languages: string[], limit = languages.length) {
  if (!languages.length) return '语言信息待补充'
  const names = languages
    .slice(0, limit)
    .map((language) => languageNames[language] ?? language)
    .join(' / ')
  return languages.length > limit ? `${names} 等 ${languages.length} 种` : names
}
export function orderStatusLabel(status: OrderStatus) { return orderStatusLabels[status] || status || '未知状态' }
export function formatOrderDate(value?: string | null) { if (!value) return '—'; const date = new Date(value); return Number.isNaN(date.getTime()) ? value : date.toLocaleString('zh-CN', { dateStyle: 'medium', timeStyle: 'short' }) }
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
