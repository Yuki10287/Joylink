import test from 'node:test'
import assert from 'node:assert/strict'
import { createServer } from 'vite'
import vue from '@vitejs/plugin-vue'
import { createSSRApp } from 'vue'
import { renderToString } from 'vue/server-renderer'

// Render the real SFC without a browser or database. This checks page structure,
// not CSS appearance or authenticated business flows.
test('site shell renders the requested page without stacking all business sections', async () => {
  const server = await createServer({
    configFile: false,
    plugins: [vue()],
    optimizeDeps: { noDiscovery: true, include: [] },
    server: { middlewareMode: true, hmr: false, watch: null },
  })
  const originalWindow = globalThis.window
  try {
    const { default: App } = await server.ssrLoadModule('/src/App.vue')
    for (const view of ['catalog', 'cart', 'orders', 'account']) {
      globalThis.window = { location: { hash: `#/${view}` } }
      const html = await renderToString(createSSRApp(App))
      assert.match(html, /aria-label="主导航"/)
      assert.match(html, /class="site-footer"/)
      for (const [panel, page] of [['auth-panel', 'account'], ['cart-panel', 'cart'], ['orders-panel', 'orders'], ['filter-panel', 'catalog']]) {
        const tag = html.match(new RegExp(`<section[^>]*class="${panel}"[^>]*>`))?.[0]
        assert.ok(tag, `${panel} is rendered`)
        assert.equal(tag.includes('display:none'), view !== page, `${panel} visibility on ${view}`)
      }
      assert.equal(html.includes('class="orders-panel admin-orders"'), false)
    }
  } finally {
    if (originalWindow === undefined) delete globalThis.window
    else globalThis.window = originalWindow
    await server.close()
  }
})
