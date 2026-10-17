import type { RouteRecordRaw } from 'vue-router'
import { SiteView } from '../domain/enums'
import CustomerLayout from '../layouts/CustomerLayout.vue'
import CatalogView from '../views/catalog/CatalogView.vue'
import GameDetailView from '../views/catalog/GameDetailView.vue'
import HomeView from '../views/home/HomeView.vue'
import AccountView from '../views/account/AccountView.vue'
import CartView from '../views/cart/CartView.vue'
import OrdersView from '../views/orders/OrdersView.vue'

export const customerRoutes: RouteRecordRaw[] = [
  {
    path: '/',
    component: CustomerLayout,
    children: [
      { path: '', name: SiteView.HOME, component: HomeView },
      { path: 'catalog', name: SiteView.CATALOG, component: CatalogView },
      { path: 'catalog/:gameId', name: SiteView.GAME_DETAIL, component: GameDetailView },
      { path: 'cart', name: SiteView.CART, component: CartView, meta: { requiresAuth: true, customerOnly: true } },
      { path: 'orders', name: SiteView.ORDERS, component: OrdersView, meta: { requiresAuth: true, customerOnly: true } },
      { path: 'account', name: SiteView.ACCOUNT, component: AccountView, meta: { requiresAuth: true, customerOnly: true } },
    ],
  },
]
