import { ElMessage } from 'element-plus'

export function showMessage(message: string, type: 'success' | 'error' | 'info' | 'warning' = 'success') {
  return ElMessage({
    message,
    type,
    offset: 84,
    duration: type === 'success' ? 3000 : 5000,
    grouping: true,
    customClass: 'joylink-message',
  })
}
