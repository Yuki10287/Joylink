<script setup lang="ts">
import { computed, nextTick, onActivated, onDeactivated, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import ConsoleStick, { type StickDirection } from './ConsoleStick.vue'
import GameCover from '../../components/GameCover.vue'
import { squareCover } from '../../shared/square-cover'
import { SiteView } from '../../domain/enums'
import type { Game } from '../../domain/types'
import { formatMoney, formatPlayers, formatLanguages } from '../../shared/format'

const props = defineProps<{ games: Game[]; loading: boolean; error: string }>()
defineEmits<{ retry: [] }>()
const router = useRouter()
const selectedIndex = ref(0)
const animateMenu = ref(false)
const showInfo = ref(false)
const menuArea = ref<'games' | 'actions'>('games')
const selectedAction = ref(0)
const device = ref<HTMLElement>()
const infoPanel = ref<HTMLElement>()
const selectedGame = computed(() => props.games[selectedIndex.value])
const ready = computed(() => Boolean(selectedGame.value) && !props.loading && !props.error)
const autoplayPaused = ref(false)
const pointerInside = ref(false)
let autoplayTimer: number | undefined
let lastWheelMove = -Infinity
function stopAutoplay() {
  window.clearInterval(autoplayTimer)
  autoplayTimer = undefined
}
function startAutoplay() {
  stopAutoplay()
  autoplayTimer = window.setInterval(() => {
    if (!ready.value || props.games.length < 2 || autoplayPaused.value || pointerInside.value || showInfo.value || document.hidden) return
    if (!device.value || device.value.contains(document.activeElement)) return
    const bounds = device.value.getBoundingClientRect()
    if (bounds.bottom <= 0 || bounds.top >= window.innerHeight) return
    selectedIndex.value = (selectedIndex.value + 1) % props.games.length
  }, 4000)
}
onMounted(() => {
  autoplayPaused.value = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  startAutoplay()
})
onActivated(startAutoplay)
onDeactivated(stopAutoplay)
onUnmounted(stopAutoplay)
watch(selectedIndex, (index, previous) => { animateMenu.value = Math.abs(index - previous) === 1 })
watch(() => props.games, (games, previous) => {
  const selectedId = previous[selectedIndex.value]?.id
  selectedIndex.value = Math.max(0, games.findIndex(game => game.id === selectedId))
})
async function focusSelection() {
  await nextTick()
  if (showInfo.value) infoPanel.value?.focus({ preventScroll: true })
  else device.value?.querySelector<HTMLElement>(menuArea.value === 'games' ? '.screen-cover.is-selected' : `[data-menu-action="${selectedAction.value}"]`)?.focus({ preventScroll: true })
}
function move(direction: number) {
  if (!ready.value) return
  selectedIndex.value = (selectedIndex.value + direction + props.games.length) % props.games.length
  void focusSelection()
}
function navigate(direction: StickDirection) {
  if (!ready.value) return
  if (showInfo.value) {
    if (direction === 'up' || direction === 'down') infoPanel.value?.scrollBy({ top: direction === 'up' ? -64 : 64 })
    else move(direction === 'left' ? -1 : 1)
    return
  }
  if (direction === 'up') menuArea.value = 'games'
  else if (direction === 'down') menuArea.value = 'actions'
  else if (menuArea.value === 'games') { move(direction === 'left' ? -1 : 1); return }
  else selectedAction.value = (selectedAction.value + (direction === 'left' ? -1 : 1) + 3) % 3
  void focusSelection()
}
function focusAction(index: number) {
  menuArea.value = 'actions'
  selectedAction.value = index
}
function openGameInfo(index: number) {
  selectedIndex.value = index
  void openCoverInfo()
}
function onMenuWheel(event: WheelEvent) {
  if (!ready.value || event.ctrlKey) return
  event.preventDefault()
  event.stopPropagation()
  const delta = Math.abs(event.deltaX) > Math.abs(event.deltaY) ? event.deltaX : event.deltaY
  if (!delta || event.timeStamp - lastWheelMove < 160) return
  lastWheelMove = event.timeStamp
  menuArea.value = 'games'
  move(delta > 0 ? 1 : -1)
}
function backToMenu() {
  showInfo.value = false
  menuArea.value = 'games'
  void focusSelection()
}
function home() {
  selectedIndex.value = 0
  selectedAction.value = 0
  backToMenu()
}
async function openCoverInfo() {
  if (!ready.value) return
  showInfo.value = true
  await focusSelection()
}
function confirmSelection() {
  if (!ready.value) return
  if (showInfo.value || (menuArea.value === 'actions' && selectedAction.value === 2)) {
    void router.push({ name: SiteView.GAME_DETAIL, params: { gameId: selectedGame.value!.id } })
  } else if (menuArea.value === 'actions' && selectedAction.value === 0) backToMenu()
  else void openCoverInfo()
}
function onKeydown(event: KeyboardEvent) {
  if (!ready.value || event.altKey || event.ctrlKey || event.metaKey || event.isComposing) return
  const actions: Record<string, () => void> = {
    ArrowLeft: () => navigate('left'), ArrowRight: () => navigate('right'),
    ArrowUp: () => navigate('up'), ArrowDown: () => navigate('down'),
    a: confirmSelection, b: backToMenu, Escape: backToMenu,
    x: () => move(1), y: () => move(-1),
    '+': () => { void openCoverInfo() }, '=': () => { void openCoverInfo() },
    '-': backToMenu, Home: home,
  }
  const action = actions[event.key.length === 1 ? event.key.toLowerCase() : event.key]
  if (action) { event.preventDefault(); action() }
}
</script>

<template>
  <div class="catalog-showcase">
    <div ref="device" class="console-device" role="region" aria-label="Switch 卡带预览" aria-describedby="console-help" tabindex="0" @keydown="onKeydown" @pointerenter="pointerInside = true" @pointerleave="pointerInside = false">
      <div class="joycon joycon-left" role="group" aria-label="左手柄">
        <button type="button" class="console-system-key console-minus" title="−：返回卡带菜单" aria-label="−：返回卡带菜单" :disabled="!ready" @click="backToMenu"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="M4 12h16" /></svg></button>
        <ConsoleStick label="左摇杆：拖动或使用方向键选择" :disabled="!ready" @direction="navigate" />
        <div class="console-pad">
          <button type="button" class="console-key key-up" title="向上选择 / 向上滚动资料" aria-label="上：选择卡带区或向上滚动资料" :disabled="!ready" @click="navigate('up')"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m7 14 5-5 5 5" /></svg></button>
          <button type="button" class="console-key key-left" title="向左选择" aria-label="左：上一项" :disabled="!ready" @click="navigate('left')"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m14 7-5 5 5 5" /></svg></button>
          <button type="button" class="console-key key-right" title="向右选择" aria-label="右：下一项" :disabled="!ready" @click="navigate('right')"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m10 7 5 5-5 5" /></svg></button>
          <button type="button" class="console-key key-down" title="向下选择 / 向下滚动资料" aria-label="下：选择功能区或向下滚动资料" :disabled="!ready" @click="navigate('down')"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m7 10 5 5 5-5" /></svg></button>
        </div>
      </div>
      <div class="console-bezel">
        <div class="console-screen" :aria-busy="loading">
          <div v-if="loading" class="screen-state" role="status"><span class="screen-loading-mark" aria-hidden="true"></span><p>正在读取卡带…</p></div>
          <div v-else-if="error" class="screen-state" role="alert"><p>{{ error }}</p><button type="button" class="screen-retry" @click="$emit('retry')">重新读取展示卡带</button></div>
          <div v-else-if="!selectedGame" class="screen-state"><p>暂时没有上架的卡带</p></div>
          <template v-else>
            <div class="screen-header">
              <span class="screen-library"><span class="screen-avatar" aria-hidden="true">J</span>卡带库</span>
              <span class="screen-position">{{ selectedIndex + 1 }} / {{ games.length }}</span>
            </div>
            <div class="screen-content">
              <div v-if="showInfo" ref="infoPanel" class="screen-info" tabindex="0" aria-label="当前卡带资料">
                <GameCover :key="selectedGame.id" :src="squareCover(selectedGame.coverUrl)" :name="selectedGame.name" />
                <div class="screen-info-copy">
                  <h2>{{ selectedGame.name }}</h2>
                  <p>{{ selectedGame.description }}</p>
                  <dl>
                    <div><dt>支持人数</dt><dd>{{ formatPlayers(selectedGame) }}</dd></div>
                    <div><dt>押金</dt><dd>{{ formatMoney(selectedGame.deposit) }}</dd></div>
                    <div><dt>语言</dt><dd>{{ formatLanguages(selectedGame.languages) }}</dd></div>
                  </dl>
                </div>
              </div>
              <div v-else class="screen-menu" @wheel="onMenuWheel">
                <p class="showcase-caption">{{ selectedGame.name }}</p>
                <div class="screen-game-viewport">
                  <ol class="screen-game-track" :class="{ 'is-instant': !animateMenu }" aria-label="在架卡带" :style="{ '--selected-index': selectedIndex }">
                    <li v-for="(game, index) in games" :key="game.id">
                      <button type="button" class="screen-cover" :class="{ 'is-selected': index === selectedIndex, 'is-menu-focused': index === selectedIndex && menuArea === 'games' }"
                        :aria-label="`查看《${game.name}》资料`"
                        :aria-current="index === selectedIndex ? 'true' : undefined" :tabindex="index === selectedIndex ? 0 : -1"
                        @focus="menuArea = 'games'" @click="openGameInfo(index)">
                        <!-- 限制横向菜单预取；末尾停靠时也保留前方可见的卡带。 -->
                        <GameCover v-if="Math.abs(index - selectedIndex) <= 4" :src="squareCover(game.coverUrl)" :name="game.name" />
                      </button>
                    </li>
                  </ol>
                </div>
              </div>
            </div>
            <div class="screen-actions" aria-label="卡带功能">
              <button type="button" class="screen-action" data-menu-action="0" :class="{ 'is-current': !showInfo && menuArea === 'actions' && selectedAction === 0 }" :aria-pressed="!showInfo" title="卡带菜单" aria-label="返回卡带菜单" @focus="focusAction(0)" @click="backToMenu">
                <span class="screen-action-icon menu-action-icon"><svg aria-hidden="true" viewBox="0 0 24 24"><rect x="3" y="3" width="7" height="7" rx="1" /><rect x="14" y="3" width="7" height="7" rx="1" /><rect x="3" y="14" width="7" height="7" rx="1" /><rect x="14" y="14" width="7" height="7" rx="1" /></svg></span>
                <span class="screen-action-label">卡带菜单</span>
              </button>
              <button type="button" class="screen-action" data-menu-action="1" :class="{ 'is-current': !showInfo && menuArea === 'actions' && selectedAction === 1 }" :aria-pressed="showInfo" title="卡带资料" aria-label="查看当前卡带资料" @focus="focusAction(1)" @click="openCoverInfo">
                <span class="screen-action-icon info-action-icon"><svg aria-hidden="true" viewBox="0 0 24 24"><rect x="5" y="3" width="14" height="18" rx="2" /><path d="M9 8h6M9 12h6M9 16h4" /></svg></span>
                <span class="screen-action-label">卡带资料</span>
              </button>
              <RouterLink class="screen-action showcase-game" data-menu-action="2" :class="{ 'is-current': !showInfo && menuArea === 'actions' && selectedAction === 2 }" :to="{ name: SiteView.GAME_DETAIL, params: { gameId: selectedGame.id } }" :aria-label="`查看《${selectedGame.name}》详情`" title="租赁详情" @focus="focusAction(2)">
                <span class="screen-action-icon rental-action-icon"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="M5 7h14l1 14H4L5 7Z" /><path d="M8 8V6a4 4 0 0 1 8 0v2" /></svg></span>
                <span class="screen-action-label">租赁详情</span>
              </RouterLink>
            </div>
            <div class="screen-footer"><span><strong>{{ formatMoney(selectedGame.dailyRent) }}</strong> / 天</span><span :class="{ 'screen-stock-empty': !selectedGame.availableStock }">{{ selectedGame.availableStock ? `可租 ${selectedGame.availableStock} 张` : '暂无库存' }}</span></div>
          </template>
        </div>
      </div>
      <div class="joycon joycon-right" role="group" aria-label="右手柄">
        <button type="button" class="console-system-key console-plus" title="＋：查看卡带资料" aria-label="＋：查看卡带资料" :disabled="!ready" @click="openCoverInfo"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="M4 12h16M12 4v16" /></svg></button>
        <div class="console-pad">
          <button type="button" class="console-key key-x" title="下一款" aria-label="X：下一款卡带" :disabled="!ready || games.length < 2" @click="move(1)">X</button>
          <button type="button" class="console-key key-y" title="上一款" aria-label="Y：上一款卡带" :disabled="!ready || games.length < 2" @click="move(-1)">Y</button>
          <button type="button" class="console-key key-a" :title="showInfo ? '查看租赁详情' : '确认选择'" :aria-label="showInfo ? 'A：查看租赁详情' : 'A：确认选择'" :disabled="!ready" @click="confirmSelection">A</button>
          <button type="button" class="console-key key-b" title="返回菜单" aria-label="B：返回卡带菜单" :disabled="!ready" @click="backToMenu">B</button>
        </div>
        <ConsoleStick label="右摇杆：拖动或使用方向键选择" :disabled="!ready" @direction="navigate" />
        <button type="button" class="console-home" title="回到第一款卡带" aria-label="Home：回到第一款卡带" :disabled="!ready" @click="home"><svg aria-hidden="true" viewBox="0 0 24 24"><path d="m4 10 8-7 8 7v10h-6v-6h-4v6H4Z" /></svg></button>
      </div>
    </div>
    <div class="console-help">
      <p id="console-help">
        <span>摇杆 / 方向键选择</span><span><kbd>A</kbd> {{ showInfo ? '租赁详情' : '确认' }}</span><span><kbd>B</kbd> 返回</span><span>＋ 资料</span>
        <button v-if="ready && games.length > 1" type="button" class="console-autoplay" :aria-label="autoplayPaused ? '继续自动轮播' : '暂停自动轮播'" :title="autoplayPaused ? '继续自动轮播' : '暂停自动轮播'" @click="autoplayPaused = !autoplayPaused">
          <svg aria-hidden="true" viewBox="0 0 24 24"><path v-if="autoplayPaused" d="M8 5.5a1 1 0 0 1 1.5-.86l10 6.5a1 1 0 0 1 0 1.72l-10 6.5A1 1 0 0 1 8 18.5Z" /><g v-else><rect x="5" y="5" width="5" height="14" rx="1.2" /><rect x="14" y="5" width="5" height="14" rx="1.2" /></g></svg>
          <span>{{ autoplayPaused ? '已暂停' : '自动轮播' }}</span>
        </button>
      </p>
    </div>
    <p class="console-announcement" role="status" aria-atomic="true">{{ ready && selectedGame ? `${selectedGame.name}，第 ${selectedIndex + 1} 款，共 ${games.length} 款，${showInfo ? '资料' : '卡带菜单'}` : '' }}</p>
  </div>
</template>
