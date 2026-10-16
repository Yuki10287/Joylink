<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElAlert, ElButton } from 'element-plus'
import { fetchGames } from '../../api/catalog'
import { SiteView } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { errorInfo } from '../../shared/errors'
import HomeShowcase from './HomeShowcase.vue'
import './home.css'

const games = ref<Game[]>([])
const loading = ref(false)
const errorMessage = ref('')

async function loadShowcase() {
  loading.value = true
  errorMessage.value = ''
  try {
    games.value = (await fetchGames({ page: 1, pageSize: 3 })).list
  } catch (cause) {
    errorMessage.value = errorInfo(cause).message
  } finally {
    loading.value = false
  }
}
onMounted(loadShowcase)
</script>

<template>
  <section class="home-hero" aria-labelledby="page-title">
    <div class="hero-copy">
      <h1 id="page-title">下一段冒险，<br />不必买下。</h1>
      <p class="hero-description">Switch 实体卡带租赁。<br />选好游戏，按自己的节奏玩。</p>
      <RouterLink class="hero-cta" :to="{ name: SiteView.CATALOG }">
        发现想玩的游戏
        <svg aria-hidden="true" viewBox="0 0 24 24"><path d="m9 6 6 6-6 6" /></svg>
      </RouterLink>
      <p class="hero-note">租期自选，3～30 天</p>
    </div>
    <HomeShowcase :games="games" :aria-busy="loading" />
  </section>
  <div class="rental-steps" aria-label="租赁流程">
    <span><b>1</b> 挑选卡带</span><span><b>2</b> 选择租期并下单</span>
    <span><b>3</b> 确认收货</span>
  </div>
  <ElAlert v-if="errorMessage" :title="errorMessage" type="error" :closable="false" show-icon>
    <ElButton text :loading="loading" @click="loadShowcase">重新读取展示卡带</ElButton>
  </ElAlert>
</template>
