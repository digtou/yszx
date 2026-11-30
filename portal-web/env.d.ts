/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** 后端代理目标（仅开发态） */
  readonly VITE_PROXY_TARGET?: string
  /** MinIO 代理目标（仅开发态） */
  readonly VITE_MINIO_TARGET?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<object, object, unknown>
  export default component
}
