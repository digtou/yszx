/**
 * 管理后台地址（D20 同域分区部署：生产环境 `/admin` 即管理端）。
 *
 * dev 下两端是独立 Vite 服务（学员端 5173 / 管理端 5174，见各自 vite.config.ts），
 * 学员端源内直接跳 `/admin` 会落到学员端自身被路由兜底，故 dev 指向管理端 dev 源。
 */
export function adminUrl(path = '/admin/login'): string {
  const origin = import.meta.env.DEV ? 'http://localhost:5174' : ''
  return origin + path
}
