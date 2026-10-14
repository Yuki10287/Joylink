export const siteViews = ['catalog', 'cart', 'orders', 'account', 'admin']

export function viewFromHash(hash) {
  const value = hash.replace(/^#\/?/, '')
  return siteViews.includes(value) ? value : 'catalog'
}

export function allowedView(view, user, checking = false) {
  if (!siteViews.includes(view)) return 'catalog'
  if (view === 'admin' && !checking && user?.role !== 'ADMIN') return 'catalog'
  return view
}
