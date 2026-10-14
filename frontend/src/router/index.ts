import { createRouter, createWebHashHistory, type RouterHistory } from 'vue-router'
import type { Pinia } from 'pinia'
import { SiteView, UserRole } from '../domain/enums'
import { useSessionStore } from '../stores/session'
import CustomerLayout from '../layouts/CustomerLayout.vue'
import AdminLayout from '../layouts/AdminLayout.vue'
import CatalogView from '../views/catalog/CatalogView.vue'
import AccountView from '../views/account/AccountView.vue'
import CartView from '../views/cart/CartView.vue'
import OrdersView from '../views/orders/OrdersView.vue'
import AdminOrdersView from '../views/admin/AdminOrdersView.vue'

export function createAppRouter(pinia: Pinia, history: RouterHistory = createWebHashHistory()) {
 const router = createRouter({
  history,
  routes: [
   { path: '/', component: CustomerLayout, children: [
    { path: '', redirect: { name: SiteView.CATALOG } },
    { path: 'catalog', name: SiteView.CATALOG, component: CatalogView },
    { path: 'cart', name: SiteView.CART, component: CartView },
    { path: 'orders', name: SiteView.ORDERS, component: OrdersView },
    { path: 'account', name: SiteView.ACCOUNT, component: AccountView },
   ] },
   { path: '/admin', component: AdminLayout, children: [{ path: '', name: SiteView.ADMIN, component: AdminOrdersView, meta: { admin: true } }] },
   { path: '/:pathMatch(.*)*', redirect: '/catalog' },
  ],
  scrollBehavior: () => ({ top: 0 }),
 })
 router.beforeEach(async to => {
  if (!to.meta.admin) return true
  const session = useSessionStore(pinia)
  await session.ensureLoaded()
  return session.currentUser?.role === UserRole.ADMIN ? true : { name: SiteView.CATALOG }
 })
 return router
}
