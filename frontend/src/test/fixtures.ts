import { AxiosError, AxiosHeaders, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { UserRole, OrderStatus, MailAttemptState } from '../domain/enums'
import type { Address, ApiResponse, Cart, OrderListItem, ShipmentNotice, Game, Order, Page, User } from '../domain/types'
export const customer: User = { id: '1', username: 'customer', email: 'customer@example.test', nickname: '顾客', role: UserRole.CUSTOMER, createdAt: '2026-10-14T12:00:00' }
export const admin: User = { ...customer, id: '9', username: 'admin', email: 'admin@example.test', nickname: '管理员', role: UserRole.ADMIN }
export const game: Game = { id: '1', categoryId: '1', categoryName: '冒险', name: '测试卡带', coverUrl: '/api/media/covers/zelda-tears-of-the-kingdom.jpg', thumbnailUrl: '/api/media/covers/thumbnails/server-selected-current.jpg', description: '测试游戏简介。', minPlayers: 1, maxPlayers: 4, dailyRent: '3.00', deposit: '100.00', availableStock: 2, languages: ['zh-CN'], published: true }
export const address: Address = { id: '1', isDefault: false, recipientName: '测试用户', phone: '12345678901', addressText: '江苏省南京市栖霞区测试地址' }
export const cart: Cart = { rentalDays: 3, items: [{ id: game.id, name: game.name, coverUrl: game.coverUrl, dailyRent: '3.00', deposit: '100.00', availableStock: 2, rentable: true }], rentAmount: '9.00', depositAmount: '100.00', totalAmount: '109.00' }
export const order: Order & OrderListItem = { id: '101', customerId: customer.id, status: OrderStatus.PENDING_PAYMENT, rentalDays: 3,
 games: [{ gameId: game.id, gameName: game.name, coverUrl: game.coverUrl }],
 rentAmount: '9.00', depositAmount: '100.00', totalAmount: '109.00', createdAt: '2026-10-14T12:00:00',
 recipientName: address.recipientName, phone: address.phone, addressText: address.addressText,
 items: [{ gameId: game.id, gameName: game.name, dailyRent: '3.00', deposit: '100.00' }],
 paymentDueAt: '2026-10-14T12:30:00', paymentResult: null, paidAt: null, cancelledAt: null, cancelReason: null,
 refundResult: null, refundAmount: null, refundedAt: null, shippingTracking: null, shippedAt: null, autoReceiveAt: null,
 receivedAt: null, receiptSource: null, returnDueAt: null, returnTracking: null, returnSubmittedAt: null, completedAt: null, overdueDays: 0 }
export const delivery: ShipmentNotice = { orderId: order.id, recipientEmail: customer.email, createdAt: order.createdAt,
 latestAttempt: { id: '201', platformMessageId: null, state: MailAttemptState.PENDING, createdAt: order.createdAt, updatedAt: order.createdAt, failureReason: null } }
export function page<T>(list: T[]): Page<T> { return { list, total: list.length, page: 1, pageSize: 10 } }
export function rawResponse<T>(config: InternalAxiosRequestConfig, data: T, status = 200): AxiosResponse<T> { return { config, data, status, statusText: String(status), headers: new AxiosHeaders({ 'Content-Type': 'application/json' }) } }
export function response<T>(config: InternalAxiosRequestConfig, data: T): AxiosResponse<ApiResponse<T>> { return rawResponse(config, { code: 'SUCCESS', message: '请求成功', data, requestId: 'test-request' }) }
export function rejectResponse(config: InternalAxiosRequestConfig, status: number, data: unknown): Promise<never> { return Promise.reject(new AxiosError('request failed', undefined, config, undefined, rawResponse(config, data, status))) }
export function deferred<T>() {
 let resolve!: (value: T) => void
 const promise = new Promise<T>(yes => { resolve = yes })
 return { promise, resolve }
}
