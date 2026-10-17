import { createRouter, createWebHashHistory, type RouterHistory } from 'vue-router'
import type { Pinia } from 'pinia'
import { SiteView, UserRole } from '../domain/enums'
import { useSessionStore } from '../stores/session'
import { customerRoutes } from './customer'
import { adminRoutes } from './admin'
import { postLoginLocation } from './authRedirect'
import LoginView from '../views/auth/LoginView.vue'
import RegisterView from '../views/auth/RegisterView.vue'

export function createAppRouter(pinia: Pinia, history: RouterHistory = createWebHashHistory()) {
  const router = createRouter({
    history,
    routes: [
      {
        path: '/login',
        name: SiteView.LOGIN,
        component: LoginView,
        meta: { guestOnly: true },
        props: route => ({
          passwordChanged: route.query.passwordChanged === '1',
          registered: route.query.registered === '1',
        }),
      },
      {
        path: '/register',
        name: SiteView.REGISTER,
        component: RegisterView,
        meta: { guestOnly: true },
      },
      ...customerRoutes,
      ...adminRoutes,
      { path: '/:pathMatch(.*)*', redirect: '/catalog' },
    ],
    scrollBehavior: (_to, _from, savedPosition) => savedPosition ?? { top: 0 },
  })
  router.beforeEach(async (to) => {
    const session = useSessionStore(pinia)
    if (!session.currentUser && (to.meta.admin || to.meta.requiresAuth || to.meta.guestOnly)) {
      await session.ensureLoaded()
    }
    if (!session.currentUser && (to.meta.admin || to.meta.requiresAuth))
      return { name: SiteView.LOGIN, query: { redirect: to.fullPath } }
    if (session.currentUser && to.meta.guestOnly)
      return postLoginLocation(router, session.currentUser.role, to.query.redirect)
    if (to.meta.admin && session.currentUser?.role !== UserRole.ADMIN)
      return { name: SiteView.CATALOG }
    if (session.currentUser?.role === UserRole.ADMIN && to.meta.customerOnly)
      return { name: SiteView.ADMIN }
  })
  return router
}
