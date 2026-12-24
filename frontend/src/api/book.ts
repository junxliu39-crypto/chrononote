import { http, unwrap } from './http'
import type { BookType, BookVO } from '@/types/domain'

export const bookApi = {
  list: () => unwrap<BookVO[]>(http.get('/books')),
  create: (payload: { bookName: string; bookType?: BookType; description?: string }) =>
    unwrap<BookVO>(http.post('/books', payload)),
  update: (id: number, payload: { bookName: string; bookType?: BookType; description?: string }) =>
    unwrap<BookVO>(http.put(`/books/${id}`, payload)),
  remove: (id: number) => unwrap<void>(http.delete(`/books/${id}`)),
  setDefault: (id: number) => unwrap<void>(http.post(`/books/${id}/default`))
}
