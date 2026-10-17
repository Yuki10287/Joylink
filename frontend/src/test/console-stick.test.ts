import { afterEach, beforeEach, expect, it, vi } from 'vitest'
import { mount, type VueWrapper } from '@vue/test-utils'
import ConsoleStick from '../views/home/ConsoleStick.vue'

let wrapper: VueWrapper
beforeEach(() => {
  vi.useFakeTimers()
  wrapper = mount(ConsoleStick, { props: { label: '拖动摇杆' } })
  Object.assign(wrapper.element, { setPointerCapture: vi.fn(), hasPointerCapture: () => true, releasePointerCapture: vi.fn() })
})
afterEach(() => { wrapper.unmount(); vi.useRealTimers() })
async function pointer(type: string, x = 0, y = 0) {
  await wrapper.trigger(type, { pointerId: 1, button: 0, clientX: x, clientY: y })
}

it('点按和小幅移动不执行操作，拖过死区后按主方向连续移动', async () => {
  await pointer('pointerdown')
  await pointer('pointermove', 2, 2)
  expect(wrapper.emitted('direction')).toBeUndefined()
  await pointer('pointerup')
  await wrapper.trigger('click')
  expect(wrapper.emitted('press')).toBeUndefined()
  await pointer('pointerdown')
  await pointer('pointermove', 20, 3)
  expect(wrapper.emitted('direction')).toEqual([['right']])
  await vi.advanceTimersByTimeAsync(530)
  expect(wrapper.emitted('direction')).toEqual([['right'], ['right'], ['right']])
  await pointer('pointermove', 2, -20)
  expect(wrapper.emitted('direction')?.at(-1)).toEqual(['up'])
  await pointer('pointerup')
  await wrapper.trigger('click')
  expect(wrapper.emitted('press')).toBeUndefined()
  expect(wrapper.get('.console-stick-cap').attributes('style')).toContain('translate(0px, 0px)')
  await vi.advanceTimersByTimeAsync(1000)
  expect(wrapper.emitted('direction')).toHaveLength(4)
})

it('回到死区、取消拖动和禁用均停止连续移动', async () => {
  await pointer('pointerdown')
  await pointer('pointermove', -20)
  await pointer('pointermove')
  await vi.advanceTimersByTimeAsync(1000)
  expect(wrapper.emitted('direction')).toEqual([['left']])
  await pointer('pointermove', 0, 20)
  await pointer('pointercancel')
  await vi.advanceTimersByTimeAsync(1000)
  expect(wrapper.emitted('direction')).toEqual([['left'], ['down']])
  await pointer('pointerdown')
  await pointer('pointermove', 20)
  await wrapper.setProps({ disabled: true })
  await vi.advanceTimersByTimeAsync(1000)
  expect(wrapper.emitted('direction')).toHaveLength(3)
  expect(wrapper.get('.console-stick-cap').attributes('style')).toContain('translate(0px, 0px)')
})

it('拖动期间卸载组件不再发送方向事件', async () => {
  const onDirection = vi.fn()
  await wrapper.setProps({ onDirection })
  await pointer('pointerdown')
  await pointer('pointermove', 20)
  wrapper.unmount()
  await vi.advanceTimersByTimeAsync(1000)
  expect(onDirection).toHaveBeenCalledExactlyOnceWith('right')
})
