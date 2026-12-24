import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { bookApi } from '@/api/book'
import { storage } from '@/utils/storage'
import type { BookVO } from '@/types/domain'

export const useBookStore = defineStore('book', () => {
  const books = ref<BookVO[]>([])
  const activeBookId = ref<number | null>(storage.getActiveBookId())

  const activeBook = computed<BookVO | null>(() => {
    if (!books.value.length) return null
    const found = books.value.find((b) => b.id === activeBookId.value)
    return found || books.value.find((b) => b.isDefault === 1) || books.value[0]
  })

  async function fetchBooks() {
    books.value = await bookApi.list()
    if (books.value.length) {
      const stillValid = books.value.some((b) => b.id === activeBookId.value)
      if (!stillValid) {
        const def = books.value.find((b) => b.isDefault === 1) || books.value[0]
        setActiveBook(def.id)
      }
    }
    return books.value
  }

  function setActiveBook(id: number) {
    activeBookId.value = id
    storage.setActiveBookId(id)
  }

  function reset() {
    books.value = []
    activeBookId.value = null
    storage.setActiveBookId(null)
  }

  return {
    books,
    activeBookId,
    activeBook,
    fetchBooks,
    setActiveBook,
    reset
  }
})
