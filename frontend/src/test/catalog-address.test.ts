import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { flushPromises, mount, type VueWrapper } from '@vue/test-utils'
import { defineComponent } from 'vue'
import { ElInputNumber, ElUpload } from 'element-plus'
import { http } from '../api/http'
import { uploadCover } from '../api/admin-catalog'
import { useSessionStore } from '../stores/session'
import { useAddresses } from '../views/account/useAddresses'
import AddressBook from '../views/account/AddressBook.vue'
import AdminCatalogView from '../views/admin/AdminCatalogView.vue'
import GameCover from '../components/GameCover.vue'
import { address, admin, customer, game, page, response, rejectResponse } from './fixtures'

let pinia: Pinia
let wrapper: VueWrapper | undefined
const original = http.defaults.adapter
beforeEach(() => {
  document.cookie = 'XSRF-TOKEN=test-token; path=/'
  pinia = createPinia()
  setActivePinia(pinia)
  useSessionStore().currentUser = customer
})
afterEach(() => {
  wrapper?.unmount()
  wrapper = undefined
  disposePinia(pinia)
  http.defaults.adapter = original
  document.body.innerHTML = ''
})

it('结算首次优先选默认地址，刷新保留顾客选择，删除所选地址后重新选择', async () => {
  let list = [
    { ...address, id: '1' },
    { ...address, id: '2', isDefault: true },
  ]
  http.defaults.adapter = async (config) => response(config, list)
  wrapper = mount(defineComponent({ setup: useAddresses, template: '<div />' }), {
    global: { plugins: [pinia] },
  })
  await flushPromises()
  const vm = wrapper.vm as unknown as { selectedAddressId: string; loadAddresses: () => Promise<void> }
  expect(vm.selectedAddressId).toBe('2')
  vm.selectedAddressId = '1'
  await vm.loadAddresses()
  expect(vm.selectedAddressId).toBe('1')
  list = [list[1]!]
  await vm.loadAddresses()
  expect(vm.selectedAddressId).toBe('2')
})

it('地址簿单独切换默认标记，不发送或覆盖收件信息，失败时保留原标记', async () => {
  let list = [
    { ...address, id: '1', isDefault: true },
    { ...address, id: '2', isDefault: false },
  ]
  const writes: unknown[] = []
  let fails = true
  http.defaults.adapter = async (config) => {
    if (config.method === 'put') {
      writes.push([config.url, config.data])
      if (fails) return rejectResponse(config, 500, { code: 'INTERNAL_ERROR', message: '保存失败' })
      list = list.map((item) => ({ ...item, isDefault: item.id === '2' }))
      return response(config, list[1])
    }
    return response(config, list)
  }
  wrapper = mount(AddressBook, { global: { plugins: [pinia] } })
  await flushPromises()
  const select = () => wrapper!.findAll('button').find((button) => button.text() === '设为默认')!
  await select().trigger('click')
  await flushPromises()
  expect(wrapper.findAll('.address-card')[0]!.text()).toContain('默认地址')
  expect(wrapper.text()).toContain('保存失败')
  fails = false
  await select().trigger('click')
  await flushPromises()
  expect(wrapper.findAll('.address-card')[1]!.text()).toContain('默认地址')
  expect(writes).toEqual([
    ['/api/account/addresses/2/default', undefined],
    ['/api/account/addresses/2/default', undefined],
  ])
})

it('封面上传使用 FormData，并沿用现有带会话和 CSRF 的请求实例', async () => {
  let received: unknown
  http.defaults.adapter = async (config) => {
    received = config.data
    return response(config, { coverUrl: game.coverUrl })
  }
  const file = new File(['image'], 'cover.png', { type: 'image/png' })
  expect(await uploadCover(file)).toEqual({ coverUrl: game.coverUrl })
  expect(received).toBeInstanceOf(FormData)
  expect((received as FormData).get('file')).toBe(file)
})

it('图片读取失败显示明确提示，并保留封面容器', async () => {
  wrapper = mount(GameCover, { props: { src: '/missing.png', name: '演示游戏' } })
  await flushPromises()
  await wrapper.get('img').trigger('error')
  expect(wrapper.text()).toContain('封面加载失败')
  expect(wrapper.find('.cover-frame').exists()).toBe(true)
})

it('管理员编辑游戏使用上传后的封面，简介为空不提交，保存时保留定价与分类', async () => {
  useSessionStore().currentUser = admin
  const writes: unknown[] = []
  http.defaults.adapter = async (config) => {
    if (config.url === '/api/admin/categories')
      return response(config, [{ id: game.categoryId, name: '冒险', enabled: true }])
    if (config.url === '/api/admin/game-covers')
      return response(config, { coverUrl: '/api/media/covers/new.png' })
    if (config.method === 'put') {
      writes.push(JSON.parse(config.data))
      return response(config, game)
    }
    return response(config, page([{ ...game, totalStock: 2, occupiedStock: 0 }]))
  }
  wrapper = mount(AdminCatalogView, { attachTo: document.body, global: { plugins: [pinia] } })
  await flushPromises()
  await wrapper
    .findAll('button')
    .find((button) => button.text() === '编辑资料')!
    .trigger('click')
  await flushPromises()
  const textarea = document.querySelector('textarea')!
  textarea.value = ''
  textarea.dispatchEvent(new Event('input', { bubbles: true }))
  const save = () =>
    Array.from(document.querySelectorAll('button')).find(
      (button) => button.textContent?.trim() === '保存游戏',
    )!
  save().click()
  await flushPromises()
  expect(writes).toHaveLength(0)
  textarea.value = '更新后的简介'
  textarea.dispatchEvent(new Event('input', { bubbles: true }))
  const upload = wrapper.getComponent(ElUpload).props('httpRequest')!
  await upload({ file: new File(['image'], 'cover.png') } as Parameters<typeof upload>[0])
  const playerFields = wrapper.findAllComponents(ElInputNumber).slice(0, 2)
  playerFields[0]!.vm.$emit('update:modelValue', 2)
  playerFields[1]!.vm.$emit('update:modelValue', 1)
  await flushPromises()
  save().click()
  await flushPromises()
  expect(writes).toHaveLength(0)
  await expect.poll(() => document.body.textContent).toContain('最多人数不能小于最少人数')
  playerFields[1]!.vm.$emit('update:modelValue', 8)
  await flushPromises()
  save().click()
  await flushPromises()
  expect(writes).toEqual([
    {
      categoryId: game.categoryId,
      name: game.name,
      coverUrl: '/api/media/covers/new.png',
      description: '更新后的简介',
      languages: game.languages,
      minPlayers: 2,
      maxPlayers: 8,
      dailyRent: game.dailyRent,
      deposit: game.deposit,
      published: game.published,
    },
  ])
})
