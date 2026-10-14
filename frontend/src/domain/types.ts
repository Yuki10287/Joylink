import type { EmailError, EmailStatus, OperatorType, OrderStatus, PaymentStatus, UserRole } from './enums'
export type Id = number
export type Money = number | string
export interface Page<T> { items: T[]; total: number; page: number; size: number }
export interface User { id: Id; email: string; nickname: string; role: UserRole }
export interface LoginInput { email: string; password: string }
export interface RegisterInput extends LoginInput { nickname: string }
export interface Game {
 id: Id; categoryId: Id | null; categoryName: string | null; name: string; description: string | null;
 coverUrl: string | null; minPlayers: number | null; maxPlayers: number | null; dailyRent: Money;
 deposit: Money; totalQuantity: number; availableQuantity: number; languages: string[];
}
export interface CatalogQuery {
 page?: number; size?: number; keyword?: string; categoryId?: number | string;
 languageCode?: string; players?: number | string; availableOnly?: boolean;
}
export interface CartItem {
 id: Id; gameId: Id; name: string; coverUrl: string | null; dailyRent: Money;
 deposit: Money; totalQuantity: number; availableQuantity: number;
}
export interface Cart { rentalDays: number; items: CartItem[]; rentAmount: Money; depositAmount: Money; payableAmount: Money }
export interface OrderAddress {
 receiverName: string; phone: string; province: string; city: string; district: string; detail: string; postalCode: string | null;
}
export interface AddressInput extends OrderAddress { isDefault: boolean }
export interface Address extends AddressInput { id: Id }
export interface OrderItem { gameId: Id; gameName: string; dailyRent: Money; deposit: Money; rentSubtotal: Money }
export interface OrderSummary { id: Id; orderNo: string; status: OrderStatus; rentalDays: number; payableAmount: Money; createdAt: string }
export interface Shipment { carrier: string; trackingNo: string; shippedAt: string }
export interface OrderHistory { id: Id; fromStatus: OrderStatus | null; toStatus: OrderStatus; operatorType: OperatorType; reason: string; createdAt: string }
export interface Order extends OrderSummary {
 rentAmount: Money; depositAmount: Money; shippingAddress: OrderAddress; items: OrderItem[];
 statusHistory: OrderHistory[]; shipment: Shipment | null; receivedAt: string | null; returnDueAt: string | null;
}
export interface PaymentRequest { requestNo: string }
export interface PaymentResult { orderId: Id; orderNo: string; requestNo: string; paymentStatus: PaymentStatus; orderStatus: OrderStatus; amount: Money }
export interface EmailDelivery { status: EmailStatus; attemptCount: number; lastError: EmailError | null; sentAt: string | null; configured: boolean }
export interface ShipmentInput { carrier: string; trackingNo: string }
