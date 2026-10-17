<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import GameCover from '../../components/GameCover.vue'
import { SiteView } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { formatMoney, formatPlayers, formatLanguages } from '../../shared/format'

const props = defineProps<{ games: Game[]; loading: boolean; error: string }>()
defineEmits<{ retry: [] }>()
const selectedIndex = ref(0)
const showInfo = ref(false)
const device = ref<HTMLElement>()
const infoPanel = ref<HTMLElement>()
const selectedGame = computed(() => props.games[selectedIndex.value])
const ready = computed(() => Boolean(selectedGame.value) && !props.loading && !props.error)
watch(() => props.games, (games, previous) => {
  const selectedId = previous[selectedIndex.value]?.id
  selectedIndex.value = Math.max(0, games.findIndex(game => game.id === selectedId))
})
function move(direction: number) {
  if (!ready.value) return
  selectedIndex.value = (selectedIndex.value + direction + props.games.length) % props.games.length
}
function home() {
  selectedIndex.value = 0
  showInfo.value = false
}
async function openCoverInfo() {
  showInfo.value = true
  await nextTick()
  infoPanel.value?.focus()
}
function onKeydown(event: KeyboardEvent) {
  if (!ready.value || event.altKey || event.ctrlKey || event.metaKey || event.isComposing) return
  const actions: Record<string, () => void> = {
    ArrowLeft: () => move(-1), ArrowRight: () => move(1),
    a: () => { void openCoverInfo() },
    b: () => {
      if (infoPanel.value?.contains(document.activeElement)) device.value?.focus()
      showInfo.value = false
    },
  }
  const action = actions[event.key.length === 1 ? event.key.toLowerCase() : event.key]
  if (action) { event.preventDefault(); action() }
}
</script>

<template>
  <div class="catalog-showcase">
    <div ref="device" class="console-device" role="region" aria-label="Switch 卡带预览" aria-describedby="console-help" tabindex="0" @keydown="onKeydown">
      <div class="joycon joycon-left" role="group" aria-label="左手柄">
        <span class="console-stick" aria-hidden="true"></span>
        <div class="console-pad">
          <button type="button" class="console-key key-up" title="查看资料" aria-label="上：查看资料" :disabled="!ready" @click="showInfo = true"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m7 14 5-5 5 5" /></svg></button>
          <button type="button" class="console-key key-left" title="上一款" aria-label="左：上一款卡带" :disabled="!ready || games.length < 2" @click="move(-1)"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m14 7-5 5 5 5" /></svg></button>
          <button type="button" class="console-key key-right" title="下一款" aria-label="右：下一款卡带" :disabled="!ready || games.length < 2" @click="move(1)"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m10 7 5 5-5 5" /></svg></button>
          <button type="button" class="console-key key-down" title="返回封面" aria-label="下：返回封面" :disabled="!ready" @click="showInfo = false"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m7 10 5 5 5-5" /></svg></button>
        </div>
        <span class="console-grip" aria-hidden="true"></span>
      </div>
      <div class="console-bezel">
        <div class="console-screen" :aria-busy="loading">
          <div v-if="loading" class="screen-state" role="status"><span class="screen-loading-mark" aria-hidden="true"></span><p>正在读取卡带…</p></div>
          <div v-else-if="error" class="screen-state" role="alert"><p>{{ error }}</p><button type="button" class="screen-retry" @click="$emit('retry')">重新读取展示卡带</button></div>
          <div v-else-if="!selectedGame" class="screen-state"><p>暂时没有上架的卡带</p></div>
          <template v-else>
            <div class="screen-header"><span>在架卡带</span><span class="screen-position">{{ selectedIndex + 1 }} / {{ games.length }}</span></div>
            <div class="screen-content">
              <div v-if="showInfo" ref="infoPanel" class="screen-info" tabindex="0" aria-label="当前卡带资料">
                <h2>{{ selectedGame.name }}</h2>
                <p>{{ selectedGame.description }}</p>
                <dl>
                  <div><dt>支持人数</dt><dd>{{ formatPlayers(selectedGame) }}</dd></div>
                  <div><dt>押金</dt><dd>{{ formatMoney(selectedGame.deposit) }}</dd></div>
                  <div><dt>语言</dt><dd>{{ formatLanguages(selectedGame.languages) }}</dd></div>
                </dl>
              </div>
              <button v-else type="button" class="screen-cover" :aria-label="`查看《${selectedGame.name}》资料`" @click="openCoverInfo">
                <GameCover :key="selectedGame.id" :src="selectedGame.coverUrl" :name="selectedGame.name" />
                <span class="showcase-caption">{{ selectedGame.name }}</span>
              </button>
            </div>
            <div class="screen-footer"><span><strong>{{ formatMoney(selectedGame.dailyRent) }}</strong> / 天</span><span :class="{ 'screen-stock-empty': !selectedGame.availableStock }">{{ selectedGame.availableStock ? `可租 ${selectedGame.availableStock} 张` : '暂无库存' }}</span></div>
          </template>
        </div>
      </div>
      <div class="joycon joycon-right" role="group" aria-label="右手柄">
        <div class="console-pad">
          <button type="button" class="console-key key-x" title="下一款" aria-label="X：下一款卡带" :disabled="!ready || games.length < 2" @click="move(1)">X</button>
          <button type="button" class="console-key key-y" title="上一款" aria-label="Y：上一款卡带" :disabled="!ready || games.length < 2" @click="move(-1)">Y</button>
          <button type="button" class="console-key key-a" title="查看资料" aria-label="A：查看资料" :aria-pressed="showInfo" :disabled="!ready" @click="showInfo = true">A</button>
          <button type="button" class="console-key key-b" title="返回封面" aria-label="B：返回封面" :aria-pressed="!showInfo" :disabled="!ready" @click="showInfo = false">B</button>
        </div>
        <span class="console-stick" aria-hidden="true"></span>
        <button type="button" class="console-home" title="回到第一款卡带" aria-label="Home：回到第一款卡带" :disabled="!ready" @click="home"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m4 10 8-7 8 7v10h-6v-6h-4v6H4Z" /></svg></button>
      </div>
    </div>
    <div class="console-help">
      <p id="console-help"><span class="console-direction-hint"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m8 6-6 6 6 6m8-12 6 6-6 6" /></svg>切换卡带</span><span><kbd>A</kbd> 资料</span><span><kbd>B</kbd> 封面</span></p>
      <RouterLink v-if="ready && selectedGame" class="showcase-game" :to="{ name: SiteView.CATALOG, query: { game: selectedGame.id } }" :aria-label="`查看《${selectedGame.name}》详情`">查看这款卡带<svg aria-hidden="true" viewBox="0 0 24 24"><path d="m9 6 6 6-6 6" /></svg></RouterLink>
    </div>
    <p class="console-announcement" role="status" aria-atomic="true">{{ ready && selectedGame ? `${selectedGame.name}，第 ${selectedIndex + 1} 款，共 ${games.length} 款，${showInfo ? '资料' : '封面'}` : '' }}</p>
  </div>
</template>
