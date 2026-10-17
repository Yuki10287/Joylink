import { onActivated, onDeactivated, onUnmounted, ref, useTemplateRef } from 'vue'
import Lenis from 'lenis'
import 'lenis/dist/lenis.css'

export function useHomeMotion() {
  const homePage = useTemplateRef<HTMLElement>('homePage')
  const rentalStory = useTemplateRef<HTMLElement>('rentalStory')
  const processStory = useTemplateRef<HTMLElement>('processStory')
  const activeStep = ref(0)
  let media: MediaQueryList | undefined
  let scroll: Lenis | undefined

  const clamp = (value: number) => Math.min(1, Math.max(0, value))
  const ease = (value: number) => { const p = clamp(value); return p * p * (3 - 2 * p) }

  function render() {
    const header = document.querySelector('.site-header')?.getBoundingClientRect().height ?? 0
    const screen = window.innerHeight - header
    const panels = [...(homePage.value?.querySelectorAll<HTMLElement>(':scope > section') ?? [])]
      .map(panel => ({ panel, bounds: panel.getBoundingClientRect() }))
    for (const { panel, bounds } of panels) {
      const entering = clamp((window.innerHeight - bounds.top) / screen)
      const leaving = clamp((bounds.bottom - header) / screen)
      const visibility = ease(Math.min(entering, leaving))
      panel.style.setProperty('--panel-visibility', visibility.toFixed(4))
      panel.style.setProperty('--panel-shift', `${(1 - visibility) * (entering < leaving ? 24 : -24)}px`)
      if (panel === rentalStory.value || panel === processStory.value) {
        const progress = clamp((header - bounds.top) / (bounds.height - screen))
        if (panel === rentalStory.value) {
          panel.style.setProperty('--rental-progress', ease(progress / .72).toFixed(4))
          panel.style.setProperty('--rental-compose', ease((progress - .08) / .5).toFixed(4))
          panel.style.setProperty('--pricing-reveal', ease((progress - .2) / .44).toFixed(4))
        } else {
          panel.style.setProperty('--process-progress', clamp(progress * 4 / 3).toFixed(4))
          activeStep.value = Math.min(3, Math.floor(progress * 4))
        }
      }
    }
  }

  function stop() {
    scroll?.destroy()
    scroll = undefined
    window.removeEventListener('resize', render)
    homePage.value?.querySelectorAll<HTMLElement>(':scope > section').forEach(panel => panel.removeAttribute('style'))
  }

  function configure() {
    stop()
    if (!media?.matches) return
    scroll = new Lenis({
      autoRaf: true,
      lerp: .06,
      wheelMultiplier: .65,
      prevent: node => node.classList.contains('screen-info'),
    })
    scroll.on('scroll', render)
    window.addEventListener('resize', render)
    render()
  }

  function cleanup() {
    stop()
    media?.removeEventListener('change', configure)
  }

  onActivated(() => {
    media = window.matchMedia('(min-width: 1101px) and (min-height: 720px) and (prefers-reduced-motion: no-preference)')
    media.addEventListener('change', configure)
    configure()
  })
  onDeactivated(cleanup)
  onUnmounted(cleanup)

  return { activeStep }
}
