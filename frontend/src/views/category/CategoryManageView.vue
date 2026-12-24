<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showFailToast, showSuccessToast, showToast } from 'vant'
import { useBookStore } from '@/stores/book'
import { useCategoryStore } from '@/stores/category'
import { categoryApi } from '@/api/category'
import type { CategoryVO } from '@/types/domain'

const router = useRouter()
const bookStore = useBookStore()
const categoryStore = useCategoryStore()

const activeType = ref<'EXPENSE' | 'INCOME'>('EXPENSE')
const showForm = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  parentId: 0,
  categoryName: '',
  sortNo: '100',
  color: '#2563EB'
})

const tree = computed(() =>
  activeType.value === 'EXPENSE' ? categoryStore.expenseTree : categoryStore.incomeTree
)

async function load() {
  if (!bookStore.books.length) await bookStore.fetchBooks()
  if (bookStore.activeBook) await categoryStore.fetchCategories(bookStore.activeBook.id, true)
}

function openCreate(parentId = 0) {
  editingId.value = null
  form.parentId = parentId
  form.categoryName = ''
  form.sortNo = '100'
  form.color = '#2563EB'
  showForm.value = true
}

function openEdit(c: CategoryVO) {
  editingId.value = c.id
  form.parentId = c.parentId
  form.categoryName = c.categoryName
  form.sortNo = String(c.sortNo)
  form.color = c.color || '#2563EB'
  showForm.value = true
}

async function save() {
  if (!form.categoryName.trim()) {
    showToast('请输入分类名称')
    return
  }
  const bookId = bookStore.activeBook?.id
  if (!bookId) return
  try {
    if (editingId.value) {
      await categoryApi.update(editingId.value, {
        categoryName: form.categoryName.trim(),
        sortNo: Number(form.sortNo) || 100,
        color: form.color
      })
      showSuccessToast('分类已更新')
    } else {
      await categoryApi.create({
        bookId,
        parentId: form.parentId,
        categoryName: form.categoryName.trim(),
        categoryType: activeType.value,
        sortNo: Number(form.sortNo) || 100,
        color: form.color
      })
      showSuccessToast('分类已新增')
    }
    showForm.value = false
    await load()
  } catch (err: any) {
    showFailToast(err.message || '保存失败')
  }
}

async function toggleStatus(c: CategoryVO) {
  try {
    await categoryApi.updateStatus(c.id, c.status === 1 ? 0 : 1)
    showSuccessToast(c.status === 1 ? '已停用（历史账单保留）' : '已启用')
    await load()
  } catch (err: any) {
    showFailToast(err.message || '操作失败')
  }
}

onMounted(load)
</script>

<template>
  <div class="cn-page">
    <van-nav-bar title="分类管理" left-arrow @click-left="router.back()">
      <template #right>
        <van-icon name="plus" size="20" @click="openCreate(0)" />
      </template>
    </van-nav-bar>

    <van-tabs v-model:active="activeType" color="#1E4E79">
      <van-tab title="支出分类" name="EXPENSE" />
      <van-tab title="收入分类" name="INCOME" />
    </van-tabs>

    <div class="cat-body">
      <div v-for="root in tree" :key="root.id" class="cn-card root-card">
        <div class="root-row">
          <div class="r-left">
            <span class="r-dot" :style="{ background: root.color || '#2563EB' }" />
            <span class="r-name" :class="{ disabled: root.status === 0 }">{{ root.categoryName }}</span>
            <van-tag v-if="root.status === 0" type="default">停用</van-tag>
          </div>
          <div class="r-ops">
            <a @click="openCreate(root.id)">+子类</a>
            <a @click="openEdit(root)">编辑</a>
            <a @click="toggleStatus(root)">{{ root.status === 1 ? '停用' : '启用' }}</a>
          </div>
        </div>
        <div v-if="root.children?.length" class="children-wrap">
          <div v-for="child in root.children" :key="child.id" class="child-chip" :class="{ disabled: child.status === 0 }" @click="openEdit(child)">
            {{ child.categoryName }}
            <span v-if="child.status === 0">(停)</span>
          </div>
        </div>
      </div>
    </div>

    <van-popup v-model:show="showForm" round position="bottom" :style="{ padding: '16px 16px 28px' }">
      <div style="text-align: center; font-weight: 600; margin-bottom: 10px">
        {{ editingId ? '编辑分类' : (form.parentId > 0 ? '新增二级分类' : '新增一级分类') }}
      </div>
      <van-field v-model="form.categoryName" label="名称" placeholder="请输入分类名称" />
      <van-field v-model="form.sortNo" type="digit" label="排序号" placeholder="越小越靠前" />
      <van-field v-model="form.color" label="主题色" placeholder="#2563EB" />
      <van-button block round type="primary" color="#1E4E79" style="margin-top: 14px" @click="save">保存</van-button>
    </van-popup>
  </div>
</template>

<style scoped>
.cat-body { padding: 12px; display: flex; flex-direction: column; gap: 10px; }
.root-row { display: flex; justify-content: space-between; align-items: center; }
.r-left { display: flex; align-items: center; gap: 8px; }
.r-dot { width: 10px; height: 10px; border-radius: 50%; }
.r-name { font-size: 14px; font-weight: 600; }
.r-name.disabled { color: #9CA3AF; text-decoration: line-through; }
.r-ops { display: flex; gap: 10px; font-size: 12px; color: var(--cn-primary); }
.children-wrap { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 10px; padding-top: 8px; border-top: 1px dashed #E5E7EB; }
.child-chip { background: #F4F6F9; border-radius: 999px; padding: 3px 10px; font-size: 12px; color: #374151; cursor: pointer; }
.child-chip.disabled { color: #9CA3AF; text-decoration: line-through; }
</style>
