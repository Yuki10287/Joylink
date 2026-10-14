import { onScopeDispose, watch } from 'vue'
import { useSessionStore } from '../stores/session'

// Cancel private requests and clear private page state before another identity can render.
export function useSessionScope(reset: () => void) {
 const session = useSessionStore()
 const controllers = new Set<AbortController>()
 function abort() { controllers.forEach(controller => controller.abort()); controllers.clear() }
 watch(() => session.revision, () => { abort(); reset() }, { flush: 'sync' })
 onScopeDispose(abort)
 function request() {
  const controller = new AbortController()
  const revision = session.revision
  controllers.add(controller)
  return {
   signal: controller.signal,
   valid: () => !controller.signal.aborted && revision === session.revision,
   done: () => controllers.delete(controller),
   abort: () => { controller.abort(); controllers.delete(controller) },
  }
 }
 return { request, abort }
}
