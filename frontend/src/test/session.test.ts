import { afterEach, beforeEach, expect, it } from 'vitest'
import { createPinia, disposePinia, setActivePinia, type Pinia } from 'pinia'
import { defineComponent, h } from 'vue'
import { mount, flushPromises, type VueWrapper } from '@vue/test-utils'
import { createMemoryHistory } from 'vue-router'
import type { AxiosResponse, InternalAxiosRequestConfig } from 'axios'
import { http } from '../api/http'
import { createAppRouter } from '../router'
import { useSessionStore } from '../stores/session'
import { useCartStore } from '../stores/cart'
import { useAddresses } from '../views/account/useAddresses'
import { useOrders } from '../views/orders/useOrders'
import { useCatalog } from '../views/catalog/useCatalog'
import { address, cart, customer, game, order, page, deferred, response } from './fixtures'
import { orderStatusLabels, emailStatusLabels, roleLabels, OrderStatus, MailAttemptState, UserRole } from '../domain/enums'
let pinia: Pinia
let wrapper: VueWrapper | undefined
const original=http.defaults.adapter
beforeEach(()=>{document.cookie='XSRF-TOKEN=test-token; path=/';pinia=createPinia();setActivePinia(pinia);http.defaults.adapter=async config=>response(config,customer)})
afterEach(()=>{wrapper?.unmount();wrapper=undefined;disposePinia(pinia);http.defaults.adapter=original})
it('ignores a late cart response after logout and a different login',async()=>{
 const session=useSessionStore(pinia)
 await session.signIn({username:customer.username,password:'password'})
 const late=deferred<AxiosResponse>()
 let oldConfig:InternalAxiosRequestConfig|undefined
 http.defaults.adapter=config=>{oldConfig=config;return late.promise}
 const store=useCartStore(pinia)
 await flushPromises();session.clear()
 http.defaults.adapter=async config=>response(config,config.url==='/api/auth/login'?{...customer,id:'2'}:{...cart,items:[]})
 await session.signIn({username:'second',password:'password'});await flushPromises()
 expect(oldConfig?.signal?.aborted).toBe(true)
 if(!oldConfig)throw new Error('old cart request did not start')
 late.resolve(response(oldConfig,cart));await flushPromises()
 expect(store.cartItemCount).toBe(0);expect(store.cartError).toBe('')
})
it('clears address state and ignores late address responses after session changes',async()=>{
 const session=useSessionStore(pinia)
 await session.signIn({username:customer.username,password:'password'})
 const late=deferred<AxiosResponse>()
 let oldConfig:InternalAxiosRequestConfig|undefined
 http.defaults.adapter=config=>{oldConfig=config;return late.promise}
 let model:ReturnType<typeof useAddresses>|undefined
 wrapper=mount(defineComponent({setup(){model=useAddresses();return()=>h('div')}}),{global:{plugins:[pinia]}})
 await flushPromises();session.clear()
 if(!oldConfig||!model)throw new Error('address request did not start')
 expect(oldConfig.signal?.aborted).toBe(true)
 late.resolve(response(oldConfig,[address]));await flushPromises()
 expect(model.addressList.value).toEqual([]);expect(model.addressError.value).toBe('')
})
it('prevents a late order response from refilling a cached page',async()=>{
 const session=useSessionStore(pinia)
 await session.signIn({username:customer.username,password:'password'})
 const late=deferred<AxiosResponse>()
 let oldConfig:InternalAxiosRequestConfig|undefined
 http.defaults.adapter=config=>{oldConfig=config;return late.promise}
 let model:ReturnType<typeof useOrders>|undefined
 const router=createAppRouter(pinia,createMemoryHistory());await router.push('/orders')
 wrapper=mount(defineComponent({setup(){model=useOrders();return()=>h('div')}}),{global:{plugins:[pinia,router]}})
 await flushPromises();session.clear()
 if(!oldConfig||!model)throw new Error('order request did not start')
 expect(oldConfig.signal?.aborted).toBe(true)
 late.resolve(response(oldConfig,page([order])));await flushPromises()
 expect(model.orderList.value).toEqual([]);expect(model.ordersError.value).toBe('')
})
it('has exhaustive typed labels for every business enum',()=>{
 expect(Object.keys(orderStatusLabels)).toEqual(Object.values(OrderStatus))
 expect(Object.keys(emailStatusLabels)).toEqual(Object.values(MailAttemptState))
 expect(Object.keys(roleLabels).sort()).toEqual(Object.values(UserRole).sort())
 expect(orderStatusLabels[OrderStatus.PENDING_PAYMENT]).toBe('待支付')
})

it('does not let a stale cart read overwrite a successful cart mutation', async () => {
 const session = useSessionStore(pinia)
 await session.signIn({ username: customer.username, password: 'password' })
 http.defaults.adapter = async config => response(config, cart)
 const store = useCartStore(pinia)
 await flushPromises()
 const late = deferred<AxiosResponse>()
 let oldConfig: InternalAxiosRequestConfig | undefined
 http.defaults.adapter = config => {
  if (config.method === 'get') { oldConfig = config; return late.promise }
  return Promise.resolve(response(config, { ...cart, rentalDays: 7 }))
 }
 const loading = store.loadCart()
 await flushPromises()
 await store.setRentalDays(7)
 if (!oldConfig) throw new Error('old cart read did not start')
 expect(oldConfig.signal?.aborted).toBe(true)
 late.resolve(response(oldConfig, cart)); await loading
 expect(store.cart?.rentalDays).toBe(7)
 expect(store.cartLoading).toBe(false)
 expect(store.cartError).toBe('')
})

it('does not let a stale order list overwrite successful receipt confirmation', async () => {
 const session = useSessionStore(pinia)
 await session.signIn({ username: customer.username, password: 'password' })
 const shipped = { ...order, status: OrderStatus.SHIPPED }
 http.defaults.adapter = async config => response(config, page([shipped]))
 let model: ReturnType<typeof useOrders> | undefined
 const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/orders')
 wrapper = mount(defineComponent({ setup() { model = useOrders(); return () => h('div') } }), { global: { plugins: [pinia, router] } })
 await flushPromises()
 if (!model) throw new Error('orders model did not mount')
 const late = deferred<AxiosResponse>()
 let oldConfig: InternalAxiosRequestConfig | undefined
 http.defaults.adapter = config => {
  if (config.method === 'get') { oldConfig = config; return late.promise }
  return Promise.resolve(response(config, { ...shipped, status: OrderStatus.RENTING, receivedAt: '2026-10-14T12:00:00', returnDueAt: '2026-10-17T12:00:00' }))
 }
 const loading = model.loadOrders()
 await flushPromises()
 model.receiptConfirmId.value = shipped.id
 await model.receiveOrder(shipped)
 if (!oldConfig) throw new Error('old orders read did not start')
 expect(oldConfig.signal?.aborted).toBe(true)
 late.resolve(response(oldConfig, page([shipped]))); await loading
 expect(model.orderList.value[0]?.status).toBe(OrderStatus.RENTING)
 expect(model.orderDetails[shipped.id]?.receivedAt).toBe('2026-10-14T12:00:00')
 expect(model.ordersLoading.value).toBe(false)
})

it('serializes payment and receipt operations across different orders', async () => {
 const session = useSessionStore(pinia)
 await session.signIn({ username: customer.username, password: 'password' })
 const shipped = { ...order, status: OrderStatus.SHIPPED }
 http.defaults.adapter = async config => response(config, page([shipped, { ...order, id: '102' }]))
 let model: ReturnType<typeof useOrders> | undefined
 const router = createAppRouter(pinia, createMemoryHistory()); await router.push('/orders')
 wrapper = mount(defineComponent({ setup() { model = useOrders(); return () => h('div') } }), { global: { plugins: [pinia, router] } })
 await flushPromises()
 if (!model) throw new Error('orders model did not mount')
 const receipt = deferred<AxiosResponse>()
 let receiptConfig: InternalAxiosRequestConfig | undefined
 const paths: string[] = []
 http.defaults.adapter = config => { paths.push(config.url ?? ''); receiptConfig = config; return receipt.promise }
 model.receiptConfirmId.value = shipped.id
 const receiving = model.receiveOrder(shipped)
 await flushPromises()
 await model.payPendingOrder({ ...order, id: '102' })
 expect(paths).toEqual(['/api/orders/101/receipt'])
 if (!receiptConfig) throw new Error('receipt request did not start')
 receipt.resolve(response(receiptConfig, { ...shipped, status: OrderStatus.RENTING }))
 await receiving
 expect(model.receiptAction.value).toBeNull()
})

it('keeps the new detail loading while a cancelled previous request settles', async () => {
 let model: ReturnType<typeof useCatalog> | undefined
 wrapper = mount(defineComponent({ setup() { model = useCatalog(); return () => h('div') } }))
 if (!model) throw new Error('catalog model did not mount')
 const first = deferred<AxiosResponse>(), second = deferred<AxiosResponse>()
 const requests: InternalAxiosRequestConfig[] = []
 http.defaults.adapter = config => { requests.push(config); return requests.length === 1 ? first.promise : second.promise }
 const firstRead = model.openDetail(game)
 await flushPromises()
 const secondGame = { ...game, id: '2', name: '第二款' }
 const secondRead = model.openDetail(secondGame)
 await flushPromises()
 const firstConfig = requests[0], secondConfig = requests[1]
 if (!firstConfig || !secondConfig) throw new Error('both detail requests must start')
 expect(firstConfig.signal?.aborted).toBe(true)
 first.resolve(response(firstConfig, game)); await firstRead
 expect(model.detailLoading.value).toBe(true)
 expect(model.selectedGame.value?.id).toBe('2')
 second.resolve(response(secondConfig, secondGame)); await secondRead
 expect(model.detailLoading.value).toBe(false)
 expect(model.selectedGame.value?.name).toBe('第二款')
})
