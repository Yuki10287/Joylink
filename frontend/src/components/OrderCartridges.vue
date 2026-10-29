<script setup lang="ts">
import { computed } from 'vue'
import type { OrderGamePreview } from '../domain/types'
import GameCover from './GameCover.vue'

const props = defineProps<{ games: OrderGamePreview[] }>()
const preview = computed(() => props.games.slice(0, 3))
// 中间卡带置顶，单张不倾斜；封面始终来自本订单，不复制装饰卡片。
function position(index: number) {
  return preview.value.length === 1 ? 0 : preview.value.length === 2 ? index - 0.5 : index - 1
}
</script>
<template>
  <div class="order-cartridges" :aria-label="`本订单共 ${games.length} 款卡带`">
    <div class="order-cartridge-fan">
      <div v-for="(game, index) in preview" :key="game.gameId" class="order-cartridge"
        :style="{ '--card-position': position(index), zIndex: index === 1 ? 3 : 2 - index }">
        <GameCover :src="game.coverUrl" :name="game.gameName" />
        <span class="order-cartridge-contacts" aria-hidden="true"></span>
      </div>
    </div>
    <span class="order-cartridge-count">{{ games.length }} 款卡带</span>
  </div>
</template>
<style scoped>
.order-cartridges { width: 170px; flex: none; text-align: center; }
.order-cartridge-fan { position: relative; height: 135px; }
.order-cartridge { position: absolute; top: 15px; left: 50%; width: 86px; height: 110px; margin-left: -43px; padding: 9px 5px 19px; border: 2px solid #45413c; border-radius: 5px 13px 5px 5px; background: var(--jl-ink); box-shadow: 0 10px 14px -9px #29272466; transform: translateX(calc(var(--card-position) * 35px)) rotate(calc(var(--card-position) * 16deg)); }
.order-cartridge :deep(.cover-frame) { width: 100%; height: 100%; min-height: 0; aspect-ratio: auto; border-radius: 2px; background: var(--jl-surface); }
.order-cartridge :deep(.el-image__inner) { object-fit: cover !important; }
.order-cartridge :deep(.cover-placeholder) { padding: 3px; font-size: 10px; }
.order-cartridge-contacts { position: absolute; bottom: 5px; left: 12px; right: 12px; height: 10px; border-radius: 1px; background: repeating-linear-gradient(90deg, #b79b60 0 4px, #292724 4px 6px); }
.order-cartridge-count { display: inline-block; color: var(--jl-muted); font-size: 12px; padding-top: 3px; }
@media (max-width: 560px) {
  .order-cartridges { width: 112px; }
  .order-cartridge-fan { height: 100px; }
  .order-cartridge { top: 13px; width: 60px; height: 78px; margin-left: -30px; padding: 6px 3px 14px; border-radius: 4px 9px 4px 4px; transform: translateX(calc(var(--card-position) * 23px)) rotate(calc(var(--card-position) * 15deg)); }
  .order-cartridge-contacts { height: 7px; bottom: 3px; left: 8px; right: 8px; background-size: 5px 100%; }
}
</style>
