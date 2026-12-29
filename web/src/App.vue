<script setup>
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { toastState } from './toast'

const route = useRoute()
const showTabs = computed(() => route.meta.tab === true)

const tabs = [
  { path: '/', label: '今日', icon: 'today' },
  { path: '/chat', label: '助手', icon: 'chat' },
  { path: '/record', label: '记录', icon: 'record' },
  { path: '/trend', label: '体重', icon: 'trend' },
  { path: '/mine', label: '我的', icon: 'mine' }
]
</script>

<template>
  <div class="app-shell">
    <main class="app-main">
      <router-view v-slot="{ Component }">
        <transition name="page" mode="out-in">
          <component :is="Component" :key="route.path" />
        </transition>
      </router-view>
    </main>

    <nav v-if="showTabs" class="tabbar">
      <router-link
        v-for="tab in tabs"
        :key="tab.path"
        :to="tab.path"
        class="tab"
        :class="{ on: route.path === tab.path }"
      >
        <svg v-if="tab.icon === 'today'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <rect x="3.5" y="5" width="17" height="15.5" rx="3.5" />
          <path d="M8 3v4M16 3v4M3.5 10h17" />
          <circle cx="12" cy="15" r="1.5" fill="currentColor" stroke="none" />
        </svg>
        <svg v-else-if="tab.icon === 'chat'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M12 4c-4.7 0-8.5 3.1-8.5 7 0 2.2 1.2 4.1 3 5.4V20l3.4-1.7c.7.2 1.4.3 2.1.3 4.7 0 8.5-3.1 8.5-7s-3.8-7.6-8.5-7.6z" />
          <path d="M8.5 11h7M8.5 14h4.5" />
        </svg>
        <svg v-else-if="tab.icon === 'record'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <rect x="4" y="3.5" width="16" height="17" rx="3.5" />
          <path d="M12 8.5v7M8.5 12h7" />
        </svg>
        <svg v-else-if="tab.icon === 'trend'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M4 19h16" />
          <path d="M5 15l4.2-4.5 3.4 2.7L19 6.5" />
          <path d="M15.5 6.5H19v3.5" />
        </svg>
        <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="8.2" r="3.7" />
          <path d="M4.8 20c.6-3.4 3.5-5.4 7.2-5.4s6.6 2 7.2 5.4" />
        </svg>
        <span>{{ tab.label }}</span>
      </router-link>
    </nav>

    <transition name="toast">
      <div v-if="toastState.visible" class="toast">{{ toastState.message }}</div>
    </transition>
  </div>
</template>
