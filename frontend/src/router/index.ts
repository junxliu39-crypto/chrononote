import { createRouter, createWebHistory } from 'vue-router'
import { storage } from '@/utils/storage'
import MobileLayout from '@/layouts/MobileLayout.vue'

const router = createRouter({
  history: createWebHistory(),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/auth/LoginView.vue'),
      meta: { public: true }
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('@/views/auth/RegisterView.vue'),
      meta: { public: true }
    },
    {
      path: '/',
      component: MobileLayout,
      redirect: '/home',
      children: [
        { path: 'home', name: 'home', component: () => import('@/views/home/HomeView.vue') },
        { path: 'bill', name: 'bill', component: () => import('@/views/bill/BillListView.vue') },
        { path: 'statistics', name: 'statistics', component: () => import('@/views/statistics/StatisticsView.vue') },
        { path: 'user', name: 'user', component: () => import('@/views/user/UserProfileView.vue') }
      ]
    },
    { path: '/transaction/add', name: 'tx-add', component: () => import('@/views/transaction/TransactionFormView.vue') },
    { path: '/transaction/edit/:id', name: 'tx-edit', component: () => import('@/views/transaction/TransactionFormView.vue') },
    { path: '/bill/detail/:id', name: 'bill-detail', component: () => import('@/views/bill/BillDetailView.vue') },
    { path: '/account', name: 'account', component: () => import('@/views/account/AccountListView.vue') },
    { path: '/account/detail/:id', name: 'account-detail', component: () => import('@/views/account/AccountDetailView.vue') },
    { path: '/book', name: 'book', component: () => import('@/views/book/BookManageView.vue') },
    { path: '/category', name: 'category', component: () => import('@/views/category/CategoryManageView.vue') }
  ]
})

router.beforeEach((to) => {
  const token = storage.getAccessToken()
  if (!to.meta.public && !token) {
    return { path: '/login', query: to.fullPath !== '/home' ? { redirect: to.fullPath } : undefined }
  }
  if (to.meta.public && token && !to.query.code) {
    return { path: '/home' }
  }
  return true
})

export default router
