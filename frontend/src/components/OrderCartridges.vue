<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue'
import { ElImageViewer } from 'element-plus'
import 'element-plus/es/components/image-viewer/style/css'
import type { Order, OrderGamePreview, OrderItem } from '../domain/types'
import { formatMoney, rentalSubtotal } from '../shared/format'
import GameCover from './GameCover.vue'

const props = defineProps<{ games: OrderGamePreview[]; order?: Order; disabled?: boolean; controlsId?: string }>()
const emit = defineEmits<{ toggle: [] }>()
const expanded = computed(() => Boolean(props.order))
type Cartridge = OrderGamePreview & { snapshot?: OrderItem }
const cartridges = computed<Cartridge[]>(() => props.order
  ? props.order.items.map(item => ({
      gameId: item.gameId, gameName: item.gameName,
      coverUrl: props.games.find(game => game.gameId === item.gameId)?.coverUrl ?? '',
      snapshot: item,
    }))
  : props.games.slice(0, 3))
const count = computed(() => props.order?.items.length ?? props.games.length)
const gallery = ref<HTMLElement>()
const previewUrl = ref('')
let previewTrigger: HTMLElement | null = null
const animations = new Set<Animation>()
let transition = 0

function position(index: number) {
  const visible = Math.min(count.value, 3)
  return visible === 1 ? 0 : visible === 2 ? index - 0.5 : index - 1
}
function activate(game: Cartridge, event: MouseEvent) {
  if (!expanded.value) emit('toggle')
  else if (game.coverUrl) {
    previewTrigger = event.currentTarget instanceof HTMLElement ? event.currentTarget : null
    previewUrl.value = game.coverUrl
  }
}
async function closePreview() {
  previewUrl.value = ''
  await nextTick()
  previewTrigger?.focus({ preventScroll: true })
}
function animate(element: HTMLElement, frames: Keyframe[], options: KeyframeAnimationOptions) {
  const animation = element.animate(frames, options)
  animations.add(animation)
  // 快速收起或卸载会取消正在播放的动画，不影响订单读取和操作结果。
  void animation.finished.catch(() => {}).finally(() => animations.delete(animation))
}
watch(expanded, async () => {
  const current = ++transition
  const element = gallery.value
  if (!element) return
  const previousHeight = element.getBoundingClientRect().height
  const before = new Map(Array.from(element.querySelectorAll<HTMLElement>('.order-cartridge-item'), item => {
    const bounds = item.getBoundingClientRect()
    return [item.dataset.gameId, { x: bounds.left + bounds.width / 2, y: bounds.top }]
  }))
  animations.forEach(animation => animation.cancel())
  await nextTick()
  if (current !== transition || !gallery.value || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
  const options = { duration: 400, easing: 'cubic-bezier(.22,.7,.2,1)' }
  animate(element, [{ height: `${previousHeight}px` }, { height: `${element.getBoundingClientRect().height}px` }], options)
  element.querySelectorAll<HTMLElement>('.order-cartridge-item').forEach(item => {
    const previous = before.get(item.dataset.gameId)
    if (previous) {
      const bounds = item.getBoundingClientRect()
      const transform = getComputedStyle(item).transform
      const end = transform === 'none' ? '' : transform
      animate(item, [
        { transform: `translate(${previous.x - bounds.left - bounds.width / 2}px, ${previous.y - bounds.top}px) ${end}` },
        { transform: end || 'none' },
      ], options)
    } else animate(item, [{ opacity: 0 }, { opacity: 1 }], options)
  })
})
onBeforeUnmount(() => {
  transition++
  animations.forEach(animation => animation.cancel())
})
</script>

<template>
  <div class="order-cartridges" :class="{ 'is-expanded': expanded }"
    :aria-label="`本订单共 ${count} 款卡带`" :aria-busy="disabled">
    <div v-if="order" class="cartridges-heading"><h4>本单卡带</h4><span>共 {{ count }} 张 · 租 {{ order.rentalDays }} 天</span></div>
    <div ref="gallery" class="order-cartridge-fan" :style="{ '--columns': Math.min(count, 3), '--mobile-columns': Math.min(count, 2) }">
      <figure v-for="(game, index) in cartridges" :key="game.gameId" class="order-cartridge-item" :data-game-id="game.gameId"
        :style="{ '--card-position': position(index), zIndex: index === 1 ? 3 : 2 - Math.min(index, 2) }">
        <button type="button" class="order-cartridge" :disabled="disabled || (expanded && !game.coverUrl)"
          :tabindex="expanded || index === Math.min(1, cartridges.length - 1) ? 0 : -1"
          :aria-label="expanded ? `放大${game.gameName}封面` : `展开本订单的 ${count} 款卡带`"
          :aria-expanded="expanded ? undefined : false" :aria-controls="expanded ? undefined : controlsId"
          @click="activate(game, $event)">
          <GameCover :src="game.coverUrl" :name="game.gameName" />
          <span class="order-cartridge-contacts" aria-hidden="true"></span>
        </button>
        <figcaption v-if="game.snapshot && order" class="order-cartridge-info">
          <h4>{{ game.gameName }}</h4>
          <p class="cartridge-quantity">Nintendo Switch <span>× 1</span></p>
          <p class="cartridge-rent">租金 <strong>{{ formatMoney(rentalSubtotal(game.snapshot.dailyRent, order.rentalDays)) }}</strong></p>
          <p class="cartridge-calculation">{{ formatMoney(game.snapshot.dailyRent) }} / 天 × {{ order.rentalDays }} 天</p>
          <p class="cartridge-deposit">押金 {{ formatMoney(game.snapshot.deposit) }}</p>
        </figcaption>
      </figure>
    </div>
    <span v-if="!expanded" class="order-cartridge-count">{{ count }} 款卡带</span>
    <ElImageViewer v-if="previewUrl" :url-list="[previewUrl]" teleported hide-on-click-modal @close="closePreview" />
  </div>
</template>

<style scoped>
.order-cartridges { width: 170px; flex: none; text-align: center; min-width: 0; }
.order-cartridge-fan { position: relative; height: 135px; }
.order-cartridge-item { position: absolute; top: 15px; left: calc(50% + var(--card-position) * 35px); width: 86px; margin: 0; transform: translateX(-50%); display: flex; flex-direction: column; align-items: center; min-width: 0; }
.order-cartridge { display: block; position: relative; width: 86px; height: 110px; padding: 9px 5px 19px; border: 2px solid #45413c; border-radius: 5px 13px 5px 5px; background: var(--jl-ink); box-shadow: 0 10px 14px -9px #29272466; transform: rotate(calc(var(--card-position) * 16deg)); cursor: pointer; transition: width .4s, height .4s, padding .4s, transform .4s cubic-bezier(.22,.7,.2,1); }
.order-cartridge:disabled { cursor: default; }
.order-cartridge:focus-visible { outline: 2px solid var(--jl-primary-strong); outline-offset: 5px; }
.order-cartridge :deep(.cover-frame) { width: 100%; height: 100%; min-height: 0; aspect-ratio: auto; border-radius: 2px; background: var(--jl-surface); }
.order-cartridge :deep(.el-image__inner) { object-fit: cover !important; }
.order-cartridge :deep(.cover-placeholder) { padding: 3px; font-size: 10px; }
.order-cartridge-contacts { position: absolute; bottom: 5px; left: 12px; right: 12px; height: 10px; border-radius: 1px; background: repeating-linear-gradient(90deg, #b79b60 0 4px, #292724 4px 6px); }
.order-cartridge-count { display: inline-block; color: var(--jl-muted); font-size: 12px; padding-top: 3px; }
.is-expanded { width: 100%; }
.cartridges-heading { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 24px; text-align: left; }
.cartridges-heading h4 { margin: 0; font-size: 16px; font-weight: 600; }
.cartridges-heading span { color: var(--jl-muted); font-size: 13px; }
.is-expanded .order-cartridge-fan { display: grid; grid-template-columns: repeat(var(--columns), minmax(0, 1fr)); gap: 32px 24px; height: auto; }
.is-expanded .order-cartridge-item { position: relative; top: auto; left: auto; width: auto; transform: none; }
.is-expanded .order-cartridge { width: 140px; height: 172px; padding: 10px 7px 26px; transform: rotate(0deg); }
.is-expanded .order-cartridge-contacts { height: 14px; bottom: 6px; left: 19px; right: 19px; }
.order-cartridge-info { margin-top: 16px; width: 100%; animation: show-item-info .28s ease-out; }
.order-cartridge-info h4 { margin: 0 0 6px; font-size: 16px; font-weight: 600; line-height: 1.7; overflow-wrap: anywhere; }
.order-cartridge-info p { margin: 0; }
.cartridge-quantity { color: var(--jl-muted); font-size: 12px; margin-bottom: 10px !important; }
.cartridge-quantity span { margin-left: 12px; }
.cartridge-rent { font-size: 13px; }
.cartridge-rent strong { font-size: 17px; font-weight: 600; margin-left: 6px; font-variant-numeric: tabular-nums; }
.cartridge-calculation, .cartridge-deposit { color: var(--jl-muted); font-size: 13px; line-height: 1.9; }
@keyframes show-item-info { from { opacity: 0; transform: translateY(6px); } to { opacity: 1; transform: none; } }
@media (max-width: 560px) {
  .order-cartridges { width: 112px; }
  .order-cartridge-fan { height: 100px; }
  .order-cartridge-item { top: 13px; left: calc(50% + var(--card-position) * 23px); width: 60px; }
  .order-cartridge { width: 60px; height: 78px; padding: 6px 3px 14px; border-radius: 4px 9px 4px 4px; }
  .order-cartridge-contacts { height: 7px; bottom: 3px; left: 8px; right: 8px; background-size: 5px 100%; }
  .is-expanded { width: 100%; }
  .is-expanded .order-cartridge-fan { grid-template-columns: repeat(var(--mobile-columns), minmax(0, 1fr)); gap: 26px 14px; }
  .is-expanded .order-cartridge { width: 108px; height: 134px; padding: 8px 5px 20px; }
  .is-expanded .order-cartridge-contacts { height: 10px; bottom: 5px; left: 14px; right: 14px; }
  .order-cartridge-info h4 { font-size: 14px; }
  .cartridge-quantity { font-size: 11px; }
  .cartridge-calculation, .cartridge-deposit { font-size: 12px; }
}
@media (prefers-reduced-motion: reduce) { .order-cartridge { transition: none; } .order-cartridge-info { animation: none; } }
</style>
