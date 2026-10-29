<script setup lang="ts">
defineProps<{ name: 'home' | 'catalog' | 'user' | 'bag' | 'wallet' | 'package' | 'truck' | 'game' | 'return' | 'pin' | 'arrow' | 'help' }>()
</script>
<template>
  <svg class="site-icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
    <path v-if="name === 'home'" d="m3 10 9-7 9 7v10H15v-7H9v7H3Z" />
    <path v-else-if="name === 'catalog'" d="M3 3h7v7H3Zm11 0h7v7h-7ZM3 14h7v7H3Zm11 0h7v7h-7Z" />
    <template v-else-if="name === 'user'"><circle cx="12" cy="8" r="4" /><path d="M4 21v-2a8 8 0 0 1 16 0v2" /></template>
    <path v-else-if="name === 'bag'" d="M5 7h14l2 14H3ZM8 8V6a4 4 0 0 1 8 0v2" />
    <path v-else-if="name === 'wallet'" d="M20 8H4V4h14v4M4 8v12h17V8Zm12 5h5v3h-5Z" />
    <path v-else-if="name === 'package'" d="m3 7 9-4 9 4v11l-9 4-9-4Zm0 0 9 4 9-4M12 11v11M7 5l9 4" />
    <template v-else-if="name === 'truck'"><path d="M3 5h11v12H3Zm11 4h4l3 4v4h-7" /><circle cx="7" cy="18" r="2" /><circle cx="18" cy="18" r="2" /></template>
    <path v-else-if="name === 'game'" d="M7 6h10c3 0 4 6 4 10s-3 4-6 0H9c-3 4-6 4-6 0S4 6 7 6Zm0 4v4m-2-2h4m6-1h.01M18 13h.01" />
    <path v-else-if="name === 'return'" d="M4 7h12a5 5 0 0 1 0 10h-5M8 3 4 7l4 4M4 16v5h5v-5Z" />
    <template v-else-if="name === 'pin'"><path d="M19 10c0 5-7 11-7 11S5 15 5 10a7 7 0 0 1 14 0Z" /><circle cx="12" cy="10" r="2" /></template>
    <path v-else-if="name === 'arrow'" d="M4 12h16m-6-6 6 6-6 6" />
    <template v-else><circle cx="12" cy="12" r="9" /><path d="M9 9a3 3 0 1 1 5 2c-2 1-2 2-2 3m0 3h.01" /></template>
  </svg>
</template>
<style scoped>.site-icon { width: 24px; height: 24px; flex: none; }</style>
