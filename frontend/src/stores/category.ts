import { defineStore } from 'pinia'
import { ref } from 'vue'
import { categoryApi } from '@/api/category'
import type { CategoryVO } from '@/types/domain'

export const useCategoryStore = defineStore('category', () => {
  const expenseTree = ref<CategoryVO[]>([])
  const incomeTree = ref<CategoryVO[]>([])

  async function fetchCategories(bookId: number, includeDisabled = false) {
    const [exp, inc] = await Promise.all([
      categoryApi.listTree(bookId, 'EXPENSE', includeDisabled),
      categoryApi.listTree(bookId, 'INCOME', includeDisabled)
    ])
    expenseTree.value = exp
    incomeTree.value = inc
  }

  function findById(id: number | null | undefined): CategoryVO | null {
    if (!id) return null
    for (const root of [...expenseTree.value, ...incomeTree.value]) {
      if (root.id === id) return root
      const child = root.children?.find((c) => c.id === id)
      if (child) return child
    }
    return null
  }

  function reset() {
    expenseTree.value = []
    incomeTree.value = []
  }

  return {
    expenseTree,
    incomeTree,
    fetchCategories,
    findById,
    reset
  }
})
