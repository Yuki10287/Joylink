import { afterEach } from 'vitest'
import { nextTick } from 'vue'
import { ElMessage } from 'element-plus'
import { config } from '@vue/test-utils'

config.global.stubs.transition = false

afterEach(async () => {
  ElMessage.closeAll()
  await nextTick()
  document.querySelectorAll('.el-message').forEach(element => element.remove())
})
