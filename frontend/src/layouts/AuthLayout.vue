<script setup lang="ts">
import { SiteView } from '../domain/enums'
defineProps<{ title: string }>()
</script>
<template>
  <div class="auth-page">
    <header class="auth-header">
      <RouterLink class="site-logo" :to="{ name: SiteView.CATALOG }" aria-label="JoyLink 首页">
        <span class="logo-mark" aria-hidden="true">J<span>•</span></span>JoyLink
      </RouterLink>
      <RouterLink class="auth-back" :to="{ name: SiteView.CATALOG }">
        <svg aria-hidden="true" viewBox="0 0 24 24"><path d="m10 5-7 7 7 7M3 12h18" /></svg>
        返回卡带库
      </RouterLink>
    </header>
    <main class="auth-main">
      <section class="auth-panel" aria-labelledby="auth-title">
        <div class="auth-heading">
          <h1 id="auth-title">{{ title }}</h1>
          <span class="console-accent" aria-hidden="true"></span>
        </div>
        <slot />
        <p class="auth-alternative"><slot name="alternative" /></p>
      </section>
    </main>
  </div>
</template>

<style scoped>
.auth-page {
  min-height: 100vh;
  min-height: 100svh;
  display: flex;
  flex-direction: column;
}
.auth-header {
  width: min(1040px, calc(100% - 64px));
  margin: 0 auto;
  padding: 24px 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 24px;
}
.auth-back {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  min-height: 44px;
  font-size: 14px;
  color: var(--jl-muted);
  text-decoration: none;
}
.auth-back:hover {
  color: var(--jl-primary-strong);
}
.auth-back svg {
  width: 18px;
  height: 18px;
  fill: none;
  stroke: currentColor;
  stroke-width: 1.7;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.auth-main {
  flex: 1;
  display: grid;
  place-items: center;
  padding: 24px 16px 80px;
}
.auth-panel {
  width: min(100%, 460px);
  padding: 36px;
  border: 1px solid var(--jl-border);
  border-radius: 16px;
  background: var(--jl-surface);
}
.auth-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 28px;
}
.auth-heading h1 {
  margin: 0;
  font-size: 28px;
  line-height: 1.4;
  letter-spacing: -0.02em;
}
.auth-panel :deep(.auth-submit) {
  width: 100%;
  margin-top: 8px;
}
.auth-alternative {
  margin: 20px 0 -8px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  color: var(--jl-muted);
  font-size: 14px;
}
.auth-alternative :deep(a) {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 44px;
  min-height: 44px;
  color: var(--jl-primary-strong);
  font-weight: 600;
  text-decoration: underline;
  text-underline-offset: 4px;
}
.auth-alternative :deep(a:hover) {
  color: var(--jl-primary-hover);
}
@media (max-width: 640px) {
  .auth-header {
    width: calc(100% - 32px);
    padding: 16px 0;
  }
  .auth-main {
    align-items: start;
    padding: 24px 16px 40px;
  }
  .auth-panel {
    padding: 28px 20px;
  }
  .auth-heading h1 {
    font-size: 26px;
  }
}
</style>
