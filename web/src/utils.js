export function pad(n) {
  return n < 10 ? '0' + n : '' + n
}

export function fmt(date) {
  return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate())
}

export function today() {
  return fmt(new Date())
}

/** 日期标签：今天 / 昨天 / 12月19日（跨年补上年份） */
export function dateLabelOf(date) {
  const now = new Date()
  if (fmt(date) === fmt(now)) {
    return '今天'
  }
  const yest = new Date(now.getFullYear(), now.getMonth(), now.getDate() - 1)
  if (fmt(date) === fmt(yest)) {
    return '昨天'
  }
  const base = date.getMonth() + 1 + '月' + date.getDate() + '日'
  return date.getFullYear() === now.getFullYear() ? base : date.getFullYear() + '年' + base
}

export function parseDate(value) {
  const parts = value.split('-')
  return new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]))
}

export function num(value) {
  const n = Number(value)
  return Number.isFinite(n) ? n : 0
}

export function round1(value) {
  return Math.round(num(value) * 10) / 10
}

export function guessMeal() {
  const hour = new Date().getHours()
  if (hour < 10) return 1
  if (hour < 15) return 2
  if (hour < 21) return 3
  return 4
}
