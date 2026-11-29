import { createApp } from 'vue';
import { createPinia } from 'pinia';
import ElementPlus from 'element-plus';
import zhCn from 'element-plus/es/locale/lang/zh-cn';
import 'element-plus/dist/index.css';
import './styles/global.css';
import './styles/campus.css';
import './styles/clarity.css';
import './styles/brand.css';
import { firstEnter, increasePulse, statusHighlight } from './utils/motion';
import App from './App.vue';
import router from './router';
document.body.classList.add('motion');
createApp(App)
  .directive('first-enter', firstEnter)
  .directive('increase-pulse', increasePulse)
  .directive('status-highlight', statusHighlight)
  .use(createPinia())
  .use(router)
  .use(ElementPlus, { locale: zhCn })
  .mount('#app');
