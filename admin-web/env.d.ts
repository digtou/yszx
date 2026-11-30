/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_PROXY_TARGET?: string
  readonly VITE_MINIO_TARGET?: string
  readonly VITE_BASE_PATH?: string
  /** 布局预览开关（仅 dev：1 开启免登录布局预览；auth 落地后移除） */
  readonly VITE_DEV_PREVIEW?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}

declare module '*.vue' {
  import type { DefineComponent } from 'vue'
  const component: DefineComponent<object, object, unknown>
  export default component
}
