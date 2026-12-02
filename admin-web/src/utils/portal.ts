/**
 * 学员前台地址（D20 同域分区部署：生产环境 `/` 即学员端）。
 *
 * dev 下管理端与学员端是两个独立 Vite 服务（5174 / 5173，见各自 vite.config.ts），
 * 管理端源内直接跳 `/` 会落到管理端自身导致 404，故 dev 指向学员端 dev 源。
 */
export function portalUrl(path = '/'): string {
  const origin = import.meta.env.DEV ? 'http://localhost:5173' : ''
  return origin + path
}
