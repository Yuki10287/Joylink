import { AxiosError, AxiosHeaders, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios'
import { UserRole, OrderStatus, EmailStatus, PaymentStatus } from '../domain/enums'
import type { Address, Cart, EmailDelivery, Game, Order, Page, PaymentResult, User } from '../domain/types'
export const customer: User = { id: 1, email: 'customer@example.test', nickname: '顾客', role: UserRole.CUSTOMER }
export const admin: User = { id: 9, email: 'admin@example.test', nickname: '管理员', role: UserRole.ADMIN }
export const game: Game = { id: 1, categoryId: 1, categoryName: '冒险', name: '测试卡带', description: '测试简介', coverUrl: null, minPlayers: 1, maxPlayers: 2, dailyRent: 3, deposit: 100, totalQuantity: 2, availableQuantity: 2, languages: ['zh-CN'] }
export const address: Address = { id: 1, receiverName: '测试用户', phone: '12345678901', province: '江苏', city: '南京', district: '栖霞', detail: '测试地址', postalCode: null, isDefault: true }
export const cart: Cart = { rentalDays: 3, items: [{ id: 1, gameId: game.id, name: game.name, coverUrl: null, dailyRent: 3, deposit: 100, totalQuantity: 2, availableQuantity: 2 }], rentAmount: 9, depositAmount: 100, payableAmount: 109 }
export const order: Order = { id: 101, orderNo: 'JL101', status: OrderStatus.PENDING_PAYMENT, rentalDays: 3, rentAmount: 9, depositAmount: 100, payableAmount: 109, createdAt: '2026-10-14T12:00:00', shippingAddress: address, items: [{ gameId: 1, gameName: game.name, dailyRent: 3, deposit: 100, rentSubtotal: 9 }], statusHistory: [], shipment: null, receivedAt: null, returnDueAt: null }
export const delivery: EmailDelivery = { status: EmailStatus.PENDING, configured: true, attemptCount: 0, lastError: null, sentAt: null }
export const payment: PaymentResult = { orderId: 101, orderNo: 'JL101', requestNo: 'request-101', orderStatus: OrderStatus.PENDING_SHIPMENT, paymentStatus: PaymentStatus.SUCCESS, amount: 109 }
export function page<T>(items: T[]): Page<T> { return { items, total: items.length, page: 1, size: 10 } }
export function response<T>(config: InternalAxiosRequestConfig, data: T, status = 200): AxiosResponse<T> { return { config, data, status, statusText: String(status), headers: new AxiosHeaders({ 'Content-Type': 'application/json' }) } }
export function rejectResponse(config: InternalAxiosRequestConfig, status: number, data: unknown): Promise<never> { return Promise.reject(new AxiosError('request failed', undefined, config, undefined, response(config, data, status))) }
export function deferred<T>() {
 let resolve!: (value: T) => void
 const promise = new Promise<T>(yes => { resolve = yes })
 return { promise, resolve }
}
