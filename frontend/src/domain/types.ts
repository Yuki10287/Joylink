import type { CancelReason, CatalogPlayerRange, CatalogSort, MailAttemptState, OrderStatus, PaymentResult, ReceiptSource, RefundResult, UserRole } from './enums'
export type Id = string
export type Money = string
export interface ApiResponse<T> { code: 'SUCCESS'; message: string; data: T; requestId: string }
export interface ValidationError { field: string; message: string }
export interface Page<T> { list: T[]; total: number; page: number; pageSize: number }
export interface User { id: Id; username: string; email: string; nickname: string; role: UserRole; createdAt: string }
export interface LoginInput { username: string; password: string }
export interface RegisterInput extends LoginInput { email: string; nickname?: string }
export interface ProfileInput { nickname: string; email: string }
export interface PasswordInput { currentPassword: string; newPassword: string }
export interface Category { id: Id; name: string; enabled: boolean }
export interface Game {
 id: Id; categoryId: Id; categoryName: string; name: string; languages: string[]; minPlayers: number; maxPlayers: number;
 coverUrl: string; thumbnailUrl: string; description: string;
 dailyRent: Money; deposit: Money; availableStock: number; published: boolean;
}
export interface CatalogQuery {
 page?: number; pageSize?: number; name?: string; categoryIds?: Id[];
 languages?: string[]; playerRanges?: CatalogPlayerRange[]; available?: boolean; sort?: CatalogSort;
}
export interface CartItem { id: Id; name: string; coverUrl: string; dailyRent: Money; deposit: Money; availableStock: number; rentable: boolean }
export interface Cart { rentalDays: number | null; items: CartItem[]; rentAmount: Money | null; depositAmount: Money; totalAmount: Money | null }
export interface AddressInput { recipientName: string; phone: string; addressText: string; isDefault?: boolean }
export interface Address extends AddressInput { id: Id; isDefault: boolean }
export interface CheckoutContent { gameIds: Id[]; rentalDays: number; addressId: Id }
export interface CheckoutInput { confirmationKey: string; content: CheckoutContent }
export interface CheckoutConfirmation extends CheckoutInput { orderId: Id | null }
export interface OrderItem { gameId: Id; gameName: string; dailyRent: Money; deposit: Money }
export interface OrderGamePreview { gameId: Id; gameName: string; coverUrl: string }
export interface OrderListItem extends OrderSummary { games: OrderGamePreview[] }
export interface OrderSummary {
 id: Id; status: OrderStatus; rentalDays: number; rentAmount: Money; depositAmount: Money; totalAmount: Money;
 createdAt: string; paymentDueAt: string; paymentResult: PaymentResult | null; paidAt: string | null;
 cancelledAt: string | null; cancelReason: CancelReason | null; refundResult: RefundResult | null;
 refundAmount: Money | null; refundedAt: string | null; shippingTracking: string | null; shippedAt: string | null;
 autoReceiveAt: string | null; receivedAt: string | null; receiptSource: ReceiptSource | null; returnDueAt: string | null;
 returnTracking: string | null; returnSubmittedAt: string | null; completedAt: string | null; overdueDays: number;
}
export interface Order extends OrderSummary, AddressInput { customerId: Id; items: OrderItem[]; games: OrderGamePreview[] }
export interface MailAttempt { id: Id; platformMessageId: string | null; state: MailAttemptState; createdAt: string; updatedAt: string; failureReason: string | null }
export interface ShipmentNotice { orderId: Id; recipientEmail: string; createdAt: string; latestAttempt: MailAttempt }
export interface ShipmentInput { tracking: string }
