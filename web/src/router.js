import { createRouter, createWebHistory } from 'vue-router'

const routes = [
  { path: '/', name: 'today', component: () => import('./views/TodayView.vue'), meta: { title: '今日', tab: true } },
  { path: '/chat', name: 'chat', component: () => import('./views/ChatView.vue'), meta: { title: '助手', tab: true } },
  { path: '/record', name: 'record', component: () => import('./views/RecordView.vue'), meta: { title: '记录', tab: true } },
  { path: '/trend', name: 'trend', component: () => import('./views/TrendView.vue'), meta: { title: '体重', tab: true } },
  { path: '/mine', name: 'mine', component: () => import('./views/MineView.vue'), meta: { title: '我的', tab: true } },
  { path: '/about', name: 'about', component: () => import('./views/AboutView.vue'), meta: { title: '隐私与条款' } },
  { path: '/:pathMatch(.*)*', redirect: '/' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    return { top: 0 }
  }
})

router.afterEach(to => {
  document.title = to.meta.title ? to.meta.title + ' · FitLife' : 'FitLife Agent'
})

export default router
