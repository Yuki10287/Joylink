import { createApp } from 'vue'
import { createPinia } from 'pinia'
import './element-styles'
import './style.css'
import './site-layout.css'
import './element-theme.css'
import './workspace.css'
import App from './App.vue'
import { createAppRouter } from './router'
const app = createApp(App)
const pinia = createPinia()
app.use(pinia)
app.use(createAppRouter(pinia))
app.mount('#app')
