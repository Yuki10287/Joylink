// 与后端 JSON 编码保持一致，不使用数值序号。
export enum UserRole { CUSTOMER = 'CUSTOMER', ADMIN = 'ADMIN' }
export enum CatalogPlayerRange { SINGLE = 'SINGLE', ONE_TO_TWO = 'ONE_TO_TWO', ONE_TO_FOUR = 'ONE_TO_FOUR', ONE_TO_EIGHT = 'ONE_TO_EIGHT', TWO = 'TWO', TWO_TO_EIGHT = 'TWO_TO_EIGHT' }
export const catalogPlayerRangeLabels: Record<CatalogPlayerRange, string> = {
 [CatalogPlayerRange.SINGLE]: '1 人',
 [CatalogPlayerRange.ONE_TO_TWO]: '1–2 人',
 [CatalogPlayerRange.ONE_TO_FOUR]: '1–4 人',
 [CatalogPlayerRange.ONE_TO_EIGHT]: '1–8 人',
 [CatalogPlayerRange.TWO]: '2 人',
 [CatalogPlayerRange.TWO_TO_EIGHT]: '2–8 人',
}
export enum CatalogSort { DEFAULT = 'DEFAULT', DAILY_RENT_ASC = 'DAILY_RENT_ASC', DAILY_RENT_DESC = 'DAILY_RENT_DESC', DEPOSIT_ASC = 'DEPOSIT_ASC', DEPOSIT_DESC = 'DEPOSIT_DESC' }
export const catalogSortLabels: Record<CatalogSort, string> = {
 [CatalogSort.DEFAULT]: '默认排序',
 [CatalogSort.DAILY_RENT_ASC]: '日租金从低到高',
 [CatalogSort.DAILY_RENT_DESC]: '日租金从高到低',
 [CatalogSort.DEPOSIT_ASC]: '押金从低到高',
 [CatalogSort.DEPOSIT_DESC]: '押金从高到低',
}
export enum OrderStatus {
 PENDING_PAYMENT = 'PENDING_PAYMENT', PENDING_SHIPMENT = 'PENDING_SHIPMENT', SHIPPED = 'SHIPPED',
 RENTING = 'RENTING', RETURNING = 'RETURNING', COMPLETED = 'COMPLETED', CANCELLED = 'CANCELLED',
}
export enum PaymentResult { SUCCESS = 'SUCCESS' }
export enum RefundResult { SUCCESS = 'SUCCESS' }
export enum ReceiptSource { CUSTOMER = 'CUSTOMER', SYSTEM = 'SYSTEM' }
export enum CancelReason { CUSTOMER = 'CUSTOMER', PAYMENT_TIMEOUT = 'PAYMENT_TIMEOUT' }
export enum MailAttemptState { PENDING = 'PENDING', QUEUED = 'QUEUED', SUBMITTED = 'SUBMITTED', FAILED = 'FAILED', CANCELLED = 'CANCELLED', UNKNOWN = 'UNKNOWN' }
export enum AuthMode { LOGIN = 'login', REGISTER = 'register' }
export enum SiteView { HOME = 'home', CATALOG = 'catalog', GAME_DETAIL = 'game-detail', CART = 'cart', ORDERS = 'orders', LOGIN = 'login', REGISTER = 'register', ACCOUNT = 'account', ADMIN = 'admin',
  ADMIN_ORDER = 'admin-order', ADMIN_CATALOG = 'admin-catalog', ADMIN_CATEGORIES = 'admin-categories', ADMIN_STATISTICS = 'admin-statistics', ADMIN_LOGS = 'admin-logs', ADMIN_PASSWORD = 'admin-password', ADMIN_CUSTOMERS = 'admin-customers', ADMIN_CUSTOMER = 'admin-customer' }
export enum ErrorCode {
 INVALID_REQUEST = 'INVALID_REQUEST', VALIDATION_FAILED = 'VALIDATION_FAILED',
 AUTHENTICATION_REQUIRED = 'AUTHENTICATION_REQUIRED', INVALID_CREDENTIALS = 'INVALID_CREDENTIALS',
 ACCESS_DENIED = 'ACCESS_DENIED', CSRF_TOKEN_INVALID = 'CSRF_TOKEN_INVALID', RESOURCE_NOT_FOUND = 'RESOURCE_NOT_FOUND',
 METHOD_NOT_ALLOWED = 'METHOD_NOT_ALLOWED', NOT_ACCEPTABLE = 'NOT_ACCEPTABLE', REQUEST_TOO_LARGE = 'REQUEST_TOO_LARGE',
 UNSUPPORTED_MEDIA_TYPE = 'UNSUPPORTED_MEDIA_TYPE', INTERNAL_ERROR = 'INTERNAL_ERROR', SERVICE_UNAVAILABLE = 'SERVICE_UNAVAILABLE',
 USERNAME_ALREADY_EXISTS = 'USERNAME_ALREADY_EXISTS', CURRENT_PASSWORD_INCORRECT = 'CURRENT_PASSWORD_INCORRECT',
 GAME_NOT_RENTABLE = 'GAME_NOT_RENTABLE', INSUFFICIENT_STOCK = 'INSUFFICIENT_STOCK', STOCK_BELOW_OCCUPIED = 'STOCK_BELOW_OCCUPIED',
 CATEGORY_NOT_EMPTY = 'CATEGORY_NOT_EMPTY', CONFIRMATION_CONTENT_MISMATCH = 'CONFIRMATION_CONTENT_MISMATCH',
 ORDER_STATE_CONFLICT = 'ORDER_STATE_CONFLICT', PAYMENT_DEADLINE_PASSED = 'PAYMENT_DEADLINE_PASSED',
 MAIL_STATE_CONFLICT = 'MAIL_STATE_CONFLICT', MAIL_VERIFICATION_FAILED = 'MAIL_VERIFICATION_FAILED',
}
export const orderStatusLabels: Record<OrderStatus, string> = {
 [OrderStatus.PENDING_PAYMENT]: '待支付', [OrderStatus.PENDING_SHIPMENT]: '待发货', [OrderStatus.SHIPPED]: '已发货',
 [OrderStatus.RENTING]: '租赁中', [OrderStatus.RETURNING]: '归还中', [OrderStatus.COMPLETED]: '已完成', [OrderStatus.CANCELLED]: '已取消',
}
export const emailStatusLabels: Record<MailAttemptState, string> = {
 [MailAttemptState.PENDING]: '待提交', [MailAttemptState.QUEUED]: '排队中', [MailAttemptState.SUBMITTED]: '已提交发送服务',
 [MailAttemptState.FAILED]: '发送失败', [MailAttemptState.CANCELLED]: '发送已取消', [MailAttemptState.UNKNOWN]: '结果待核实',
}
export const roleLabels: Record<UserRole, string> = { [UserRole.ADMIN]: '管理员', [UserRole.CUSTOMER]: '顾客' }
export const viewTitles: Record<SiteView, string> = {
 [SiteView.ADMIN_ORDER]: '订单详情', [SiteView.ADMIN_CUSTOMERS]: '客户管理', [SiteView.ADMIN_CUSTOMER]: '客户详情',
 [SiteView.HOME]: '首页', [SiteView.CATALOG]: '卡带库',
 [SiteView.GAME_DETAIL]: '卡带详情', [SiteView.CART]: '我的租赁车', [SiteView.ORDERS]: '我的订单',
 [SiteView.LOGIN]: '登录', [SiteView.REGISTER]: '注册', [SiteView.ACCOUNT]: '账户与地址', [SiteView.ADMIN]: '管理后台', [SiteView.ADMIN_CATALOG]: '目录与库存',
 [SiteView.ADMIN_CATEGORIES]: '游戏分类', [SiteView.ADMIN_STATISTICS]: '运营统计', [SiteView.ADMIN_LOGS]: '操作日志', [SiteView.ADMIN_PASSWORD]: '修改密码',
}
export const paymentResultLabels: Record<PaymentResult, string> = { [PaymentResult.SUCCESS]: '支付成功' }
export const refundResultLabels: Record<RefundResult, string> = { [RefundResult.SUCCESS]: '退款成功' }
export const receiptSourceLabels: Record<ReceiptSource, string> = { [ReceiptSource.CUSTOMER]: '本人确认收货', [ReceiptSource.SYSTEM]: '系统自动收货' }
export const cancelReasonLabels: Record<CancelReason, string> = { [CancelReason.CUSTOMER]: '本人取消', [CancelReason.PAYMENT_TIMEOUT]: '支付超时取消' }
