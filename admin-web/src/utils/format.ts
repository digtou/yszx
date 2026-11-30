/**
 * 展示格式化工具：后端时间已转 Asia/Shanghai 展示值（ISO 形如 2026-11-30T21:54:29），
 * 前端仅做显示格式化，不再做时区换算（04 §2.11）。
 */

/** ISO 时间 → 'YYYY-MM-DD HH:mm'；空值显示占位符 */
export function formatDateTime(value: string | null | undefined, placeholder = '-'): string {
  if (!value) return placeholder
  return value.replace('T', ' ').slice(0, 16)
}

/** ISO 时间 → 'YYYY-MM-DD HH:mm:ss' */
export function formatDateTimeFull(value: string | null | undefined, placeholder = '-'): string {
  if (!value) return placeholder
  return value.replace('T', ' ').slice(0, 19)
}
