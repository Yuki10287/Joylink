<script setup lang="ts">
import GameCover from '../../components/GameCover.vue'
import { SiteView } from '../../domain/enums'
import type { Game } from '../../domain/types'

defineProps<{ games: Game[] }>()
</script>

<template>
  <div class="catalog-showcase">
    <span class="showcase-controllers" aria-hidden="true"></span>
    <div class="showcase-stack" v-if="games.length">
      <div
        v-for="(game, index) in games.slice(1, 3)"
        :key="game.id"
        class="showcase-back"
        :class="`showcase-back-${index + 1}`"
        aria-hidden="true"
      >
        <GameCover :src="game.coverUrl" :name="game.name" />
      </div>
      <RouterLink
        v-for="game in games.slice(0, 1)"
        :key="game.id"
        class="showcase-game"
        aria-label="浏览卡带库"
        :to="{ name: SiteView.CATALOG }"
      >
        <GameCover :src="game.coverUrl" :name="game.name" />
        <span class="showcase-caption">
          <span>{{ game.name }}</span>
          <svg aria-hidden="true" viewBox="0 0 24 24"><path d="m9 5 7 7-7 7" /></svg>
        </span>
      </RouterLink>
    </div>
    <svg v-else class="showcase-cartridge" viewBox="0 0 180 210" aria-hidden="true">
      <path
        d="M34 10h112l24 24v146a20 20 0 0 1-20 20H30a20 20 0 0 1-20-20V30a20 20 0 0 1 14-20Z"
        fill="var(--jl-ink)"
      />
      <rect x="35" y="28" width="110" height="116" rx="8" fill="var(--jl-surface)" />
      <path
        d="M89 55v41q0 22-23 22"
        fill="none"
        stroke="var(--jl-primary)"
        stroke-width="14"
        stroke-linecap="round"
      />
      <circle cx="114" cy="74" r="8" fill="var(--jl-blue)" />
      <path d="M48 165v20m21-20v20m21-20v20m21-20v20m21-20v20" stroke="#d6b676" stroke-width="10" />
    </svg>
  </div>
</template>
