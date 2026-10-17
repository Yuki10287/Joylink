import { expect, it } from 'vitest'
import { formatOrderDate, orderOverdueDays, paymentSecondsLeft } from '../shared/format'
import { OrderStatus } from '../domain/enums'
import { order } from './fixtures'

it('接口时间按本地时间显示', () => {
  const display = formatOrderDate('2026-10-17T00:30:00.123456')
  expect(display).toContain('2026年10月17日')
  expect(display).toContain('00:30')
})

it('支付倒计时沿用订单截止时间', () => {
  const pending = { ...order, paymentDueAt: '2026-10-17T00:30:00' }
  expect(paymentSecondsLeft(pending, Date.parse('2026-10-17T00:29:00'))).toBe(60)
  expect(paymentSecondsLeft(pending, Date.parse('2026-10-17T00:30:00'))).toBe(0)
})

it('跨日归还刚超出截止为逾期一天', () => {
  const renting = { ...order, status: OrderStatus.RENTING, returnDueAt: '2026-10-17T00:00:00' }
  const due = Date.parse('2026-10-17T00:00:00')
  expect(orderOverdueDays(renting, due)).toBe(0)
  expect(orderOverdueDays(renting, due + 1)).toBe(1)
})
