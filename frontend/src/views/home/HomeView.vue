<script setup lang="ts">
import { onActivated, onDeactivated, onUnmounted, ref } from 'vue'
import { fetchGames } from '../../api/catalog'
import { SiteView } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { errorInfo } from '../../shared/errors'
import GameCover from '../../components/GameCover.vue'
import HomeShowcase from './HomeShowcase.vue'
import { useHomeMotion } from './useHomeMotion'
import './home.css'
import './home-guide.css'

const games = ref<Game[]>([])
const loading = ref(false)
const errorMessage = ref('')
const { activeStep } = useHomeMotion()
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
  <div ref="homePage" class="home-page">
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
    <section ref="rentalStory" class="home-rental-story" aria-labelledby="rental-plan-title">
      <div class="home-rental-plan">
        <div class="rental-duration">
          <h2 id="rental-plan-title">玩 3 天，<br />还是 30 天？</h2>
          <p>中间每一天，都能选。<br />确认收货后起租，同单卡带使用相同租期。</p>
          <div v-if="!loading && !errorMessage && games.length" class="rental-cartridges" aria-hidden="true">
            <div v-for="(game, index) in games.slice(0, 3)" :key="game.id" class="rental-cartridge"
              :style="{ '--card-position': index - (Math.min(games.length, 3) - 1) / 2 }">
              <GameCover :src="game.coverUrl" :name="game.name" />
              <span class="cartridge-contacts" />
            </div>
          </div>
        </div>
        <div class="rental-pricing">
          <h3>租金按天算。<br />归还退押金。</h3>
          <dl>
            <div>
              <dt>租金</dt>
              <dd>
                <p>日租金 × 租赁天数，多款卡带合并计算。</p>
              </dd>
            </div>
            <div>
              <dt>押金</dt>
              <dd>
                <p>同单卡带归还收齐后，退回全部押金。租金不退。</p>
              </dd>
            </div>
          </dl>
          <p class="rental-payment-total">应付金额 <span>=</span> 租金 <span>+</span> 押金</p>
        </div>
        <span class="rental-story-progress" aria-hidden="true" />
      </div>
    </section>

    <section ref="processStory" class="home-process-story" aria-labelledby="rental-process-title">
      <div class="home-rental-process">
        <div class="home-section-heading">
          <h2 id="rental-process-title">怎么租<br />怎么还</h2>
          <p>发货进度、归还时间<br />都在「我的订单」</p>
        </div>
        <ol class="rental-process-list">
          <li :class="{ 'is-current': activeStep === 0 }">
            <span class="rental-step-number" aria-hidden="true">1</span>
            <h3>挑选卡带</h3>
            <p>选好游戏加入租赁车，可以一次租多款</p>
          </li>
          <li :class="{ 'is-current': activeStep === 1 }">
            <span class="rental-step-number" aria-hidden="true">2</span>
            <h3>确认订单</h3>
            <p>选好租期和地址，支付租金与押金</p>
          </li>
          <li :class="{ 'is-current': activeStep === 2 }">
            <span class="rental-step-number" aria-hidden="true">3</span>
            <h3>收货开玩</h3>
            <p>确认收货后开始计租，到期时间见订单</p>
          </li>
          <li :class="{ 'is-current': activeStep === 3 }">
            <span class="rental-step-number" aria-hidden="true">4</span>
            <h3>寄回卡带</h3>
            <p>整单寄回并填写快递单号<br />店家收齐后退还押金</p>
          </li>
        </ol>
      </div>
    </section>

    <section class="home-rental-faq" aria-labelledby="rental-faq-title">
      <div class="rental-faq-intro">
        <h2 id="rental-faq-title">租赁须知</h2>
        <RouterLink class="home-catalog-link" :to="{ name: SiteView.CATALOG }">
          浏览卡带库
          <svg aria-hidden="true" viewBox="0 0 24 24"><path d="M5 12h14m-6-6 6 6-6 6" /></svg>
        </RouterLink>
      </div>
      <div class="rental-faq-list">
        <details>
          <summary>租期从什么时候开始？<span aria-hidden="true" /></summary>
          <p>确认收货时起租；未手动确认的，发货满 72 小时自动起租。每个租赁日为 24 小时，具体截止时间见订单。</p>
        </details>
        <details>
          <summary>可以一次租多款游戏吗？<span aria-hidden="true" /></summary>
          <p>可以，每款最多一张。同单游戏使用相同租期，需要一起归还。</p>
        </details>
        <details>
          <summary>下单后还能取消吗？<span aria-hidden="true" /></summary>
          <p>发货前可在「我的订单」取消，已支付的租金和押金全额退回。发货后需要走归还流程。</p>
        </details>
        <details>
          <summary>租的是卡带，还是主机？<span aria-hidden="true" /></summary>
          <p>只租实体游戏卡带，不包含主机和手柄。游玩人数和支持语言可在卡带库查看。</p>
        </details>
        <p class="rental-demo-note">演示平台：支付与退款均为模拟操作，不发生真实扣款。</p>
      </div>
    </section>
  </div>
</template>
