<script setup lang="ts">
import { computed } from 'vue'
import type { CategoryVO } from '@/types/domain'
import { storage } from '@/utils/storage'

const props = defineProps<{
  categories: CategoryVO[]
  modelValue: number | null
  type: 'EXPENSE' | 'INCOME'
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', id: number): void
}>()

const recentItems = computed(() => {
  const ids = storage.getRecentCategoryIds(props.type)
  const map = new Map<number, CategoryVO>()
  for (const root of props.categories) {
    map.set(root.id, root)
    for (const c of root.children || []) map.set(c.id, c)
  }
  return ids.map((id) => map.get(id)).filter((x): x is CategoryVO => Boolean(x))
})

const selectedRoot = computed(() => {
  for (const root of props.categories) {
    if (root.id === props.modelValue) return root
    if (root.children?.some((c) => c.id === props.modelValue)) return root
  }
  return null
})

function select(id: number) {
  emit('update:modelValue', id)
}
</script>

<template>
  <div class="cat-picker">
    <div v-if="recentItems.length" class="recent-row">
      <span class="recent-label">最近</span>
      <button
        v-for="item in recentItems"
        :key="`r-${item.id}`"
        type="button"
        class="recent-chip"
        :class="{ active: modelValue === item.id }"
        @click="select(item.id)"
      >
        {{ item.categoryName }}
      </button>
    </div>

    <div class="cat-grid">
      <button
        v-for="cat in categories"
        :key="cat.id"
        type="button"
        class="cat-cell"
        :class="{ active: selectedRoot?.id === cat.id }"
        @click="select(cat.id)"
      >
        <span class="cat-icon" :style="{ background: selectedRoot?.id === cat.id ? (cat.color || '#1E4E79') : '#F3F4F6', color: selectedRoot?.id === cat.id ? '#fff' : (cat.color || '#4B5563') }">
          <van-icon :name="cat.icon || 'label-o'" size="19" />
        </span>
        <span class="cat-name">{{ cat.categoryName }}</span>
      </button>
    </div>

    <div v-if="selectedRoot && selectedRoot.children?.length" class="child-row">
      <button
        type="button"
        class="child-chip"
        :class="{ active: modelValue === selectedRoot.id }"
        @click="select(selectedRoot.id)"
      >
        {{ selectedRoot.categoryName }}（通用）
      </button>
      <button
        v-for="child in selectedRoot.children"
        :key="child.id"
        type="button"
        class="child-chip"
        :class="{ active: modelValue === child.id }"
        @click="select(child.id)"
      >
        {{ child.categoryName }}
      </button>
    </div>
  </div>
</template>

<style scoped>
.cat-picker {
  padding: 8px 12px;
}
.recent-row {
  display: flex;
  align-items: center;
  gap: 6px;
  overflow-x: auto;
  padding-bottom: 8px;
}
.recent-label {
  font-size: 11px;
  color: #6B7280;
  white-space: nowrap;
}
.recent-chip {
  border: 1px solid #E5E7EB;
  background: #fff;
  border-radius: 999px;
  padding: 3px 10px;
  font-size: 12px;
  white-space: nowrap;
  cursor: pointer;
}
.recent-chip.active {
  border-color: var(--cn-primary);
  background: var(--cn-primary-soft);
  color: var(--cn-primary);
  font-weight: 600;
}
.cat-grid {
  display: grid;
  grid-template-columns: repeat(5, 1fr);
  gap: 10px 6px;
}
.cat-cell {
  border: 0;
  background: transparent;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  cursor: pointer;
  padding: 2px;
}
.cat-icon {
  width: 40px;
  height: 40px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  transition: all 0.15s ease;
}
.cat-name {
  font-size: 11px;
  color: #374151;
}
.cat-cell.active .cat-name {
  color: var(--cn-primary);
  font-weight: 600;
}
.child-row {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 10px;
  padding-top: 8px;
  border-top: 1px dashed #E5E7EB;
}
.child-chip {
  border: 1px solid #E5E7EB;
  background: #F9FAFB;
  border-radius: 999px;
  padding: 4px 10px;
  font-size: 12px;
  color: #374151;
  cursor: pointer;
}
.child-chip.active {
  border-color: var(--cn-primary);
  background: var(--cn-primary);
  color: #fff;
}
</style>
