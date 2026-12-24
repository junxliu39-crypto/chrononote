<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'

const route = useRoute()
const router = useRouter()

const active = computed(() => {
  const p = route.path
  if (p.startsWith('/bill')) return 'bill'
  if (p.startsWith('/statistics')) return 'statistics'
  if (p.startsWith('/user')) return 'user'
  return 'home'
})

function go(path: string) {
  if (route.path !== path) router.push(path)
}
</script>

<template>
  <div class="cn-mobile-layout">
    <router-view />

    <nav class="cn-tabbar" aria-label="底部导航">
      <button type="button" class="cn-tab-item" :class="{ active: active === 'home' }" @click="go('/home')">
        <van-icon name="wap-home-o" size="22" />
        <span>首页</span>
      </button>
      <button type="button" class="cn-tab-item" :class="{ active: active === 'bill' }" @click="go('/bill')">
        <van-icon name="orders-o" size="22" />
        <span>账单</span>
      </button>
      <div class="cn-tab-add-wrap">
        <button type="button" class="cn-tab-add" aria-label="记账" @click="go('/transaction/add')">
          <van-icon name="plus" size="24" color="#fff" />
        </button>
        <span class="cn-tab-add-label">记账</span>
      </div>
      <button type="button" class="cn-tab-item" :class="{ active: active === 'statistics' }" @click="go('/statistics')">
        <van-icon name="bar-chart-o" size="22" />
        <span>统计</span>
      </button>
      <button type="button" class="cn-tab-item" :class="{ active: active === 'user' }" @click="go('/user')">
        <van-icon name="user-o" size="22" />
        <span>我的</span>
      </button>
    </nav>
  </div>
</template>

<style scoped>
.cn-mobile-layout {
  min-height: 100vh;
}
.cn-tabbar {
  position: fixed;
  bottom: 0;
  left: 50%;
  transform: translateX(-50%);
  width: 100%;
  max-width: 430px;
  height: 62px;
  background: #ffffff;
  border-top: 1px solid #E5E7EB;
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  align-items: center;
  z-index: 100;
  padding-bottom: env(safe-area-inset-bottom, 0);
}
.cn-tab-item {
  border: 0;
  background: transparent;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  font-size: 11px;
  color: #6B7280;
  cursor: pointer;
  padding: 6px 0;
}
.cn-tab-item.active {
  color: var(--cn-primary);
  font-weight: 600;
}
.cn-tab-add-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  margin-top: -18px;
}
.cn-tab-add {
  width: 48px;
  height: 48px;
  border-radius: 50%;
  border: 3px solid #ffffff;
  background: linear-gradient(135deg, var(--cn-primary), var(--cn-primary-bright));
  box-shadow: 0 6px 14px rgba(37, 99, 235, 0.35);
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.cn-tab-add-label {
  font-size: 10px;
  color: var(--cn-primary);
  font-weight: 600;
  margin-top: 1px;
}
</style>
