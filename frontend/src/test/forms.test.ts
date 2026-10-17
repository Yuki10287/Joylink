import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory } from 'vue-router'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { ErrorCode, SiteView } from '../domain/enums'
import { useSessionStore } from '../stores/session'
import { address, customer, rejectResponse, response } from './fixtures'
import App from '../App.vue'
import LoginView from '../views/auth/LoginView.vue'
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
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    if (config.method === 'get') return response(config, [])
    calls.push(JSON.parse(config.data))
    return response(config, customer)
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/login')
  wrapper = mount(LoginView, { global: { plugins: [pinia, router] } })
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
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    paths.push(config.url ?? '')
    return response(config, customer)
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/orders')
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await flushPromises()
  await wrapper.get('.auth-alternative a').trigger('click')
  await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.REGISTER)
  expect(router.currentRoute.value.query.redirect).toBe('/orders')
  await wrapper.get('input[name="username"]').setValue('new_customer')
  await wrapper.get('input[name="email"]').setValue('demo@example.com')
  await wrapper.get('input[name="password"]').setValue('password')
  expect(wrapper.get('input[name="confirmPassword"]').element.closest('.el-form-item')?.classList.contains('is-required')).toBe(true)
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(paths).toHaveLength(0)
  await expect.poll(() => wrapper!.text()).toContain('请再次输入密码')
  await wrapper.get('input[name="confirmPassword"]').setValue('different')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(paths).toHaveLength(0)
  await expect.poll(() => wrapper!.text()).toContain('两次输入的密码不一致')
  await wrapper.get('input[name="confirmPassword"]').setValue('password')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(paths).toEqual(['/api/auth/register'])
  expect(router.currentRoute.value.name).toBe(SiteView.LOGIN)
  expect(router.currentRoute.value.query.redirect).toBe('/orders')
  expect(document.querySelector('.el-message')?.textContent).toContain('注册成功')
  expect(wrapper.find('input[name="confirmPassword"]').exists()).toBe(false)
  expect(useSessionStore(pinia).currentUser).toBeNull()
})

it('注册被拒绝时停留在注册页，保留输入并显示服务端错误', async () => {
  http.defaults.adapter = async (config) => {
    if (config.url === '/api/account') return rejectResponse(config, 401, { code: ErrorCode.AUTHENTICATION_REQUIRED })
    return rejectResponse(config, 409, { code: ErrorCode.USERNAME_ALREADY_EXISTS, message: '该用户名已被使用，请换一个用户名。' })
  }
  const router = createAppRouter(pinia, createMemoryHistory())
  await router.push('/register')
  wrapper = mount(App, { global: { plugins: [pinia, router] } })
  await flushPromises()
  await wrapper.get('input[name="username"]').setValue('existing_customer')
  await wrapper.get('input[name="email"]').setValue('demo@example.com')
  await wrapper.get('input[name="password"]').setValue('password')
  await wrapper.get('input[name="confirmPassword"]').setValue('password')
  await wrapper.get('form').trigger('submit')
  await flushPromises()
  expect(router.currentRoute.value.name).toBe(SiteView.REGISTER)
  expect(wrapper.text()).toContain('该用户名已被使用')
  expect((wrapper.get('input[name="username"]').element as HTMLInputElement).value).toBe('existing_customer')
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
  expect(document.querySelector('.el-message')?.textContent).toContain('收货地址已添加')
})
