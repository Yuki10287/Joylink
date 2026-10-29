<script setup lang="ts">
import { onActivated, onDeactivated, onUnmounted, ref } from 'vue'
import { fetchGames } from '../../api/catalog'
import { SiteView } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { errorInfo } from '../../shared/errors'
import GameCard from '../../components/GameCard.vue'
import SiteIcon from '../../components/SiteIcon.vue'
import { ElAlert, ElButton, ElEmpty, ElSkeleton } from 'element-plus'
import '../catalog/catalog.css'
import HomeShowcase from './HomeShowcase.vue'
import './home.css'

const games = ref<Game[]>([])
const loading = ref(false)
const errorMessage = ref('')
let controller: AbortController | undefined

async function loadShowcase() {
  controller?.abort()
  const request = new AbortController()
  controller = request
  loading.value = true
  errorMessage.value = ''
  try {
    const published: Game[] = []
    let page = 1
    while (!request.signal.aborted) {
      const result = await fetchGames({ page, pageSize: 100 }, request.signal)
      if (request.signal.aborted) return
      published.push(...result.list)
      if (!result.list.length || result.page * result.pageSize >= result.total) break
      page++
    }
    games.value = [...new Map(published.map(game => [game.id, game])).values()]
  } catch (cause) {
    if (!request.signal.aborted) errorMessage.value = errorInfo(cause).message
  } finally {
    if (!request.signal.aborted) loading.value = false
  }
}
onActivated(loadShowcase)
onDeactivated(() => controller?.abort())
onUnmounted(() => controller?.abort())
</script>

<template>
  <div class="home-page">
    <section class="home-hero" aria-labelledby="page-title">
      <div class="hero-copy">
        <h1 id="page-title">下一段冒险，<br />不必买下。</h1>
        <p class="hero-description">Switch 实体卡带租赁，<br />3～30 天，自由选择。</p>
        <RouterLink class="hero-cta" :to="{ name: SiteView.CATALOG }">
          浏览卡带库
          <svg aria-hidden="true" viewBox="0 0 24 24"><path d="m9 6 6 6-6 6" /></svg>
        </RouterLink>
      </div>
      <HomeShowcase :games="games" :loading="loading" :error="errorMessage" @retry="loadShowcase" />
    </section>
    <section class="home-library" aria-labelledby="home-library-title">
      <div class="home-library-heading">
        <div><h2 id="home-library-title">下一张，想玩什么？</h2><p>挑一张喜欢的，开启下一段冒险。</p></div>
        <RouterLink :to="{ name: SiteView.CATALOG }">更多卡带<SiteIcon name="arrow" /></RouterLink>
      </div>
      <ElSkeleton v-if="loading" :rows="4" animated aria-label="正在读取卡带" />
      <ElAlert v-else-if="errorMessage" :title="errorMessage" type="error" :closable="false"><ElButton text @click="loadShowcase">重新读取卡带</ElButton></ElAlert>
      <div v-else-if="games.length" class="game-grid"><GameCard v-for="game in games.slice(0, 4)" :key="game.id" :game="game" /></div>
      <ElEmpty v-else description="暂时没有上架卡带" />
      <p class="home-library-foot">3～30 天自由租 · 确认收货后起租 · 整单归还收齐退押金</p>
    </section>
  </div>
</template>
