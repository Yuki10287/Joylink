import type { RouteRecordRaw } from 'vue-router'
import { SiteView } from '../domain/enums'

export const adminRoutes: RouteRecordRaw[] = [
  {
    path: '/admin',
    component: () => import('../layouts/AdminLayout.vue'),
    meta: { admin: true },
    children: [
      { path: 'customers', name: SiteView.ADMIN_CUSTOMERS, component: () => import('../views/admin/AdminCustomersView.vue') },
      { path: 'customers/:customerId', name: SiteView.ADMIN_CUSTOMER, component: () => import('../views/admin/AdminCustomerDetailView.vue') },
      { path: 'password', name: SiteView.ADMIN_PASSWORD, component: () => import('../views/admin/AdminPasswordView.vue') },
      { path: '', redirect: { name: SiteView.ADMIN } },
      { path: 'orders', name: SiteView.ADMIN, component: () => import('../views/admin/AdminOrdersView.vue') },
      {
        path: 'catalog',
        name: SiteView.ADMIN_CATALOG,
        component: () => import('../views/admin/AdminCatalogView.vue'),
      },
      {
        path: 'categories',
        name: SiteView.ADMIN_CATEGORIES,
        component: () => import('../views/admin/AdminCategoriesView.vue'),
      },
      {
        path: 'statistics',
        name: SiteView.ADMIN_STATISTICS,
        component: () => import('../views/admin/AdminStatisticsView.vue'),
      },
      {
        path: 'logs',
        name: SiteView.ADMIN_LOGS,
        component: () => import('../views/admin/AdminLogsView.vue'),
      },
    ],
  },
]
