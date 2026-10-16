import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { http } from '../api/http'
import { useSessionStore } from '../stores/session'
import { address, customer, response } from './fixtures'
import AccountView from '../views/account/AccountView.vue'
import AddressBook from '../views/account/AddressBook.vue'

let pinia: Pinia
let wrapper: VueWrapper | undefined
const original = http.defaults.adapter
beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token; path=/'
  pinia = createPinia()
  setActivePinia(pinia)
  useSessionStore(pinia).authChecking = false
})
afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  disposePinia(pinia)
  http.defaults.adapter = original
})

it('登录表单阻止无效用户名，合法输入仍按原契约登录', async () => {
  const calls: unknown[] = []
  http.defaults.adapter = async (config) => {
    if (config.method === 'get') return response(config, [])
    calls.push(JSON.parse(config.data))
    return response(config, customer)
  }
  wrapper = mount(AccountView, { global: { plugins: [pinia] } })
  await wrapper.get('input[name="username"]').setValue('x')
  await wrapper.get('input[name="password"]').setValue('password')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(calls).toHaveLength(0)
  await expect.poll(() => wrapper!.text()).toContain('用户名须为 3～30 位')
  await wrapper.get('input[name="username"]').setValue('customer')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(calls).toEqual([{ username: 'customer', password: 'password' }])
  expect(useSessionStore(pinia).currentUser?.id).toBe(customer.id)
})

it('注册表单校验确认密码，成功后回到登录且不自动建立会话', async () => {
  const paths: string[] = []
  http.defaults.adapter = async (config) => {
    paths.push(config.url ?? '')
    return response(config, customer)
  }
  wrapper = mount(AccountView, { global: { plugins: [pinia] } })
  await wrapper.get('[id="tab-register"]').trigger('click')
  await wrapper.get('input[name="username"]').setValue('new_customer')
  await wrapper.get('input[name="email"]').setValue('demo@example.com')
  await wrapper.get('input[name="password"]').setValue('password')
  await wrapper.get('input[name="confirmPassword"]').setValue('different')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(paths).toHaveLength(0)
  await expect.poll(() => wrapper!.text()).toContain('两次输入的密码不一致')
  await wrapper.get('input[name="confirmPassword"]').setValue('password')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(paths).toEqual(['/api/auth/register'])
  expect(wrapper.text()).toContain('注册成功')
  expect(wrapper.find('input[name="confirmPassword"]').exists()).toBe(false)
  expect(useSessionStore(pinia).currentUser).toBeNull()
})

it('地址表单校验手机号后才提交，保留现有字段和刷新流程', async () => {
  useSessionStore(pinia).currentUser = customer
  const writes: unknown[] = []
  http.defaults.adapter = async (config) => {
    if (config.method === 'post') {
      writes.push(JSON.parse(config.data))
      return response(config, address)
    }
    return response(config, [])
  }
  wrapper = mount(AddressBook, { global: { plugins: [pinia] } })
  await flushPromises()
  await wrapper.get('.address-heading button').trigger('click')
  await wrapper.get('input[autocomplete="name"]').setValue('演示收件人')
  await wrapper.get('input[autocomplete="tel"]').setValue('123')
  await wrapper.get('input[autocomplete="street-address"]').setValue('演示地址 1 号')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(writes).toHaveLength(0)
  await expect.poll(() => wrapper!.text()).toContain('联系电话必须为 11 位数字')
  await wrapper.get('input[autocomplete="tel"]').setValue('13800000000')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(writes).toEqual([
    { recipientName: '演示收件人', phone: '13800000000', addressText: '演示地址 1 号', isDefault: false },
  ])
  expect(wrapper.text()).toContain('收货地址已添加')
})
