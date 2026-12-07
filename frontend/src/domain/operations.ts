import type { Id, Money } from './types'

export interface OrderStatistics {
  orderCount: number
  simulatedRentIncome: Money
  games: { gameId: Id; gameName: string; rentalCount: number }[]
}
export enum OperationAction {
  ORDER_STATE_CHANGED = 'ORDER_STATE_CHANGED',
  ORDER_CREATE = 'ORDER_CREATE',
  ORDER_PAY = 'ORDER_PAY',
  ORDER_CANCEL = 'ORDER_CANCEL',
  ORDER_SHIP = 'ORDER_SHIP',
  ORDER_RECEIVE = 'ORDER_RECEIVE',
  ORDER_RETURN = 'ORDER_RETURN',
  ORDER_COMPLETE = 'ORDER_COMPLETE',
  SHIPMENT_MAIL_ATTEMPT = 'SHIPMENT_MAIL_ATTEMPT',
  SHIPMENT_MAIL_QUERY = 'SHIPMENT_MAIL_QUERY',
  SHIPMENT_MAIL_RETRY = 'SHIPMENT_MAIL_RETRY',
  ADDRESS_CREATED = 'ADDRESS_CREATED',
  ADDRESS_UPDATED = 'ADDRESS_UPDATED',
  ADDRESS_DELETED = 'ADDRESS_DELETED',
  CATEGORY_CREATED = 'CATEGORY_CREATED',
  CATEGORY_UPDATED = 'CATEGORY_UPDATED',
  CATEGORY_DELETED = 'CATEGORY_DELETED',
  GAME_CREATED = 'GAME_CREATED',
  GAME_UPDATED = 'GAME_UPDATED',
  GAME_STOCK_CHANGED = 'GAME_STOCK_CHANGED',
  GAME_VIEWED = 'GAME_VIEWED',
  CUSTOMER_PROFILE_UPDATED = 'CUSTOMER_PROFILE_UPDATED',
}
export enum EntityType {
  ORDER = 'ORDER',
  SHIPMENT_NOTICE = 'SHIPMENT_NOTICE',
  ADDRESS = 'ADDRESS',
  CATEGORY = 'CATEGORY',
  GAME = 'GAME',
  ACCOUNT = 'ACCOUNT',
}
export enum OperationResult {
  SUCCESS = 'SUCCESS',
  REJECTED = 'REJECTED',
  FAILED = 'FAILED',
}
export enum ActorKind {
  CUSTOMER = 'CUSTOMER',
  ADMIN = 'ADMIN',
  SYSTEM = 'SYSTEM',
  ANONYMOUS = 'ANONYMOUS',
}
export enum OperationSource {
  REQUEST = 'REQUEST',
  SCHEDULER = 'SCHEDULER',
}
export interface OperationLog {
  id: Id
  actorKind: ActorKind
  actorId: Id | null
  source: OperationSource
  action: OperationAction
  entityType: EntityType
  entityId: Id | null
  result: OperationResult
  detail: Record<string, unknown> | null
  occurredAt: string
  recordedAt: string
}
export interface OperationLogQuery {
  action?: OperationAction | ''
  entityType?: EntityType | ''
  entityId?: Id
  result?: OperationResult | ''
  page?: number
}
export const operationActionLabels: Record<OperationAction, string> = {
  ORDER_STATE_CHANGED: '订单状态变更',
  ORDER_CREATE: '创建订单',
  ORDER_PAY: '模拟支付',
  ORDER_CANCEL: '取消订单',
  ORDER_SHIP: '登记发货',
  ORDER_RECEIVE: '确认收货',
  ORDER_RETURN: '提交归还',
  ORDER_COMPLETE: '确认整单归还',
  SHIPMENT_MAIL_ATTEMPT: '提交发货邮件',
  SHIPMENT_MAIL_QUERY: '核实邮件结果',
  SHIPMENT_MAIL_RETRY: '重试发货邮件',
  ADDRESS_CREATED: '新增地址',
  ADDRESS_UPDATED: '修改地址',
  ADDRESS_DELETED: '删除地址',
  CATEGORY_CREATED: '新增分类',
  CATEGORY_UPDATED: '修改分类',
  CATEGORY_DELETED: '删除分类',
  GAME_CREATED: '新增游戏',
  GAME_UPDATED: '修改游戏资料',
  GAME_STOCK_CHANGED: '调整总库存',
  GAME_VIEWED: '浏览游戏详情',
  CUSTOMER_PROFILE_UPDATED: '修改客户资料',
}
export const entityTypeLabels: Record<EntityType, string> = {
  ORDER: '订单',
  SHIPMENT_NOTICE: '发货通知',
  ADDRESS: '地址',
  CATEGORY: '分类',
  GAME: '游戏',
  ACCOUNT: '客户账户',
}
export const operationResultLabels: Record<OperationResult, string> = {
  SUCCESS: '成功',
  REJECTED: '已拒绝',
  FAILED: '失败',
}
export const actorKindLabels: Record<ActorKind, string> = {
  CUSTOMER: '顾客',
  ADMIN: '管理员',
  SYSTEM: '系统',
  ANONYMOUS: '未登录访客',
}
export const operationSourceLabels: Record<OperationSource, string> = {
  REQUEST: '用户请求',
  SCHEDULER: '定时任务',
}
