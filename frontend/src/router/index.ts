import { createRouter, createWebHashHistory, type RouterHistory } from 'vue-router'
import type { Pinia } from 'pinia'
import { SiteView, UserRole } from '../domain/enums'
import { useSessionStore } from '../stores/session'
import { customerRoutes } from './customer'
import { adminRoutes } from './admin'

export function createAppRouter(pinia: Pinia, history: RouterHistory = createWebHashHistory()) {
  const router = createRouter({
    history,
    routes: [...customerRoutes, ...adminRoutes, { path: '/:pathMatch(.*)*', redirect: '/catalog' }],
    scrollBehavior: () => ({ top: 0 }),
  })
  router.beforeEach(async (to) => {
    const session = useSessionStore(pinia)
    if (to.meta.admin) {
      await session.ensureLoaded()
      if (!session.currentUser) return { name: SiteView.ACCOUNT }
      if (session.currentUser.role !== UserRole.ADMIN) return { name: SiteView.CATALOG }
    }
    if (
      session.currentUser?.role === UserRole.ADMIN &&
      (to.meta.customerOnly || to.name === SiteView.ACCOUNT)
    )
      return { name: SiteView.ADMIN }
  })
  return router
}
