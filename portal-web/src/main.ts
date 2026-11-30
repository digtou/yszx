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
// 学员端以原型视觉为准，通过主题变量覆盖适配（02 §1.2）
app.use(ElementPlus, { locale: zhCn })

app.mount('#app')
