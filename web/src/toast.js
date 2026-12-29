import { reactive } from 'vue'

export const toastState = reactive({
  message: '',
  visible: false
})

let timer = null

export function toast(message) {
  toastState.message = message
  toastState.visible = true
  clearTimeout(timer)
  timer = setTimeout(() => {
    toastState.visible = false
  }, 1800)
}
