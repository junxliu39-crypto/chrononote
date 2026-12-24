<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { showConfirmDialog, showFailToast, showSuccessToast, showToast } from 'vant'
import { useBookStore } from '@/stores/book'
import { bookApi } from '@/api/book'
import { BOOK_TYPE_LABELS, type BookType, type BookVO } from '@/types/domain'

const router = useRouter()
const bookStore = useBookStore()

const showForm = ref(false)
const editingId = ref<number | null>(null)
const form = reactive({
  bookName: '',
  bookType: 'PERSONAL' as BookType,
  description: ''
})

function openCreate() {
  editingId.value = null
  form.bookName = ''
  form.bookType = 'PERSONAL'
  form.description = ''
  showForm.value = true
}

function openEdit(b: BookVO) {
  editingId.value = b.id
  form.bookName = b.bookName
  form.bookType = b.bookType
  form.description = b.description || ''
  showForm.value = true
}

async function save() {
  if (!form.bookName.trim()) {
    showToast('请输入账本名称')
    return
  }
  try {
    if (editingId.value) {
      await bookApi.update(editingId.value, { ...form, bookName: form.bookName.trim() })
      showSuccessToast('账本已更新')
    } else {
      await bookApi.create({ ...form, bookName: form.bookName.trim() })
      showSuccessToast('账本已创建')
    }
    showForm.value = false
    await bookStore.fetchBooks()
  } catch (err: any) {
    showFailToast(err.message || '保存失败')
  }
}

async function setDefault(id: number) {
  try {
    await bookApi.setDefault(id)
    bookStore.setActiveBook(id)
    await bookStore.fetchBooks()
    showSuccessToast('已设为默认账本')
  } catch (err: any) {
    showFailToast(err.message || '操作失败')
  }
}

async function removeBook(b: BookVO) {
  try {
    await showConfirmDialog({ title: `删除账本「${b.bookName}」？`, message: '删除后该账本将不再显示。' })
    await bookApi.remove(b.id)
    await bookStore.fetchBooks()
    showSuccessToast('已删除')
  } catch (err: any) {
    if (err === 'cancel') return
    showFailToast(err?.message || '删除失败')
  }
}

onMounted(() => bookStore.fetchBooks())
</script>

<template>
  <div class="cn-page">
    <van-nav-bar title="账本管理" left-arrow @click-left="router.back()">
      <template #right>
        <van-icon name="plus" size="20" @click="openCreate" />
      </template>
    </van-nav-bar>

    <div class="book-body">
      <div v-for="b in bookStore.books" :key="b.id" class="cn-card book-card">
        <div class="b-top">
          <div>
            <div class="b-name">
              {{ b.bookName }}
              <van-tag v-if="b.isDefault === 1" type="primary" plain>默认</van-tag>
              <van-tag type="default" plain>{{ BOOK_TYPE_LABELS[b.bookType] }}</van-tag>
            </div>
            <div class="cn-muted" style="margin-top: 4px">{{ b.description || '无描述' }}</div>
          </div>
          <van-button size="mini" round plain @click="bookStore.setActiveBook(b.id); router.push('/home')">进入</van-button>
        </div>
        <div class="b-ops">
          <a @click="openEdit(b)">编辑</a>
          <a v-if="b.isDefault !== 1" @click="setDefault(b.id)">设为默认</a>
          <a v-if="b.isDefault !== 1 && bookStore.books.length > 1" class="danger" @click="removeBook(b)">删除</a>
        </div>
      </div>
    </div>

    <van-popup v-model:show="showForm" round position="bottom" :style="{ padding: '16px 16px 28px' }">
      <div style="text-align: center; font-weight: 600; margin-bottom: 10px">{{ editingId ? '编辑账本' : '新建账本' }}</div>
      <van-field v-model="form.bookName" label="账本名称" placeholder="如：旅行账本" />
      <div class="type-row">
        <button
          v-for="(label, code) in BOOK_TYPE_LABELS"
          :key="code"
          type="button"
          class="t-chip"
          :class="{ active: form.bookType === code }"
          @click="form.bookType = code as BookType"
        >
          {{ label }}
        </button>
      </div>
      <van-field v-model="form.description" label="描述" placeholder="选填" />
      <van-button block round type="primary" color="#1E4E79" style="margin-top: 14px" @click="save">保存</van-button>
    </van-popup>
  </div>
</template>

<style scoped>
.book-body { padding: 12px; display: flex; flex-direction: column; gap: 10px; }
.b-top { display: flex; justify-content: space-between; align-items: flex-start; }
.b-name { font-size: 15px; font-weight: 600; display: flex; align-items: center; gap: 6px; }
.b-ops { display: flex; gap: 14px; font-size: 12px; color: var(--cn-primary); margin-top: 10px; padding-top: 8px; border-top: 1px solid #F3F4F6; }
.b-ops .danger { color: var(--cn-expense); }
.type-row { display: flex; flex-wrap: wrap; gap: 6px; padding: 8px 14px; }
.t-chip { border: 1px solid #E5E7EB; background: #F9FAFB; border-radius: 999px; padding: 4px 10px; font-size: 12px; cursor: pointer; }
.t-chip.active { border-color: var(--cn-primary); background: var(--cn-primary); color: #fff; }
</style>
