import { createApp } from 'vue'
import { createPinia } from 'pinia'
import ElementPlus from 'element-plus'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import 'element-plus/dist/index.css'

import App from './App.vue'
import router from './router'
import './styles/index.css'

const app = createApp(App)

app.use(createPinia())
app.use(router)
// 学员端「杂志编辑风」设计系统（styles/index.css：墨与纸 + Element Plus 主题覆写）
app.use(ElementPlus, { locale: zhCn })

app.mount('#app')
