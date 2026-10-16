import type { RouteRecordRaw } from 'vue-router'
import { SiteView } from '../domain/enums'

export const adminRoutes: RouteRecordRaw[] = [
  {
    path: '/admin',
    component: () => import('../layouts/AdminLayout.vue'),
    meta: { admin: true },
    children: [
      { path: '', redirect: { name: SiteView.ADMIN } },
      { path: 'orders', name: SiteView.ADMIN, component: () => import('../views/admin/AdminOrdersView.vue') },
      { path: 'catalog', name: SiteView.ADMIN_CATALOG, component: () => import('../views/admin/AdminCatalogView.vue') },
    ],
  },
]
