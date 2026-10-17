<script setup lang="ts">
import { onDeactivated, onUnmounted, ref, watch } from 'vue'

export type StickDirection = 'up' | 'down' | 'left' | 'right'
const props = defineProps<{ label: string; disabled?: boolean }>()
const emit = defineEmits<{ direction: [direction: StickDirection] }>()
const stick = ref<HTMLElement>()
const offset = ref({ x: 0, y: 0 })
const dragging = ref(false)
let pointerId: number | undefined
let origin = { x: 0, y: 0 }
let direction: StickDirection | undefined
let repeatTimer: number | undefined

function stopRepeat() {
  window.clearTimeout(repeatTimer)
  repeatTimer = undefined
}
function updateDirection(next: StickDirection | undefined) {
  if (next === direction) return
  stopRepeat()
  direction = next
  if (!next) return
  emit('direction', next)
  repeatTimer = window.setTimeout(function repeat() {
    if (!direction) return
    emit('direction', direction)
    repeatTimer = window.setTimeout(repeat, 180)
  }, 350)
}
function start(event: PointerEvent) {
  if (props.disabled || event.button !== 0 || pointerId !== undefined) return
  pointerId = event.pointerId
  origin = { x: event.clientX, y: event.clientY }
  dragging.value = true
  stick.value?.setPointerCapture(event.pointerId)
}
function move(event: PointerEvent) {
  if (event.pointerId !== pointerId) return
  const x = event.clientX - origin.x
  const y = event.clientY - origin.y
  const distance = Math.hypot(x, y)
  const scale = distance > 12 ? 12 / distance : 1
  offset.value = { x: x * scale, y: y * scale }
  if (distance < 6) { updateDirection(undefined); return }
  updateDirection(Math.abs(x) > Math.abs(y) ? (x < 0 ? 'left' : 'right') : (y < 0 ? 'up' : 'down'))
}
function finish() {
  stopRepeat()
  direction = undefined
  dragging.value = false
  offset.value = { x: 0, y: 0 }
  const captured = pointerId
  pointerId = undefined
  if (captured !== undefined && stick.value?.hasPointerCapture(captured)) stick.value.releasePointerCapture(captured)
}
onDeactivated(finish)
onUnmounted(finish)
watch(() => props.disabled, disabled => { if (disabled) finish() })
</script>

<template>
  <div ref="stick" class="console-stick" role="group" aria-roledescription="摇杆" :tabindex="disabled ? -1 : 0" :class="{ 'is-dragging': dragging }" :aria-label="label" :title="label" :aria-disabled="disabled"
    @pointerdown="start" @pointermove="move" @pointerup="finish" @pointercancel="finish" @lostpointercapture="finish">
    <span class="console-stick-cap" :style="{ transform: `translate(${offset.x}px, ${offset.y}px)` }" />
  </div>
</template>
