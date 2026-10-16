import type { LocationQueryValue, RouteLocationRaw, Router } from 'vue-router'
import { SiteView, UserRole } from '../domain/enums'

export function postLoginLocation(
  router: Router,
  role: UserRole,
  redirect: LocationQueryValue | LocationQueryValue[] | undefined,
): RouteLocationRaw {
  if (typeof redirect === 'string' && redirect.startsWith('/') && !redirect.startsWith('//')) {
    const target = router.resolve(redirect)
    if (
      target.name && !target.meta.guestOnly &&
      (!target.meta.admin || role === UserRole.ADMIN) &&
      (!target.meta.customerOnly || role === UserRole.CUSTOMER)
    ) {
      return { name: target.name, params: target.params, query: target.query, hash: target.hash }
    }
  }
  return { name: role === UserRole.ADMIN ? SiteView.ADMIN : SiteView.ACCOUNT }
}
