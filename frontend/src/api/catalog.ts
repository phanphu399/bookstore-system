import { http } from '@/api/client.ts'
import { cleanParams } from '@/lib/params.ts'
import type { PageResponse } from '@/types/api.ts'
import type {
  AuthorResponse,
  AuthorUpsertRequest,
  CatalogNameQuery,
  CategoryResponse,
  CategoryUpsertRequest,
  PublisherResponse,
  PublisherUpsertRequest,
} from '@/types/catalog.ts'

export const categoriesApi = {
  async list(): Promise<CategoryResponse[]> {
    const { data } = await http.get<CategoryResponse[]>('/categories')
    return data
  },
  async create(payload: CategoryUpsertRequest): Promise<CategoryResponse> {
    const { data } = await http.post<CategoryResponse>('/categories', payload)
    return data
  },
  async update(id: string, payload: CategoryUpsertRequest): Promise<CategoryResponse> {
    const { data } = await http.put<CategoryResponse>(`/categories/${id}`, payload)
    return data
  },
  async remove(id: string): Promise<void> {
    await http.delete(`/categories/${id}`)
  },
}

export const authorsApi = {
  async search(query: CatalogNameQuery = {}): Promise<PageResponse<AuthorResponse>> {
    const { data } = await http.get<PageResponse<AuthorResponse>>('/authors', {
      params: cleanParams(query),
    })
    return data
  },
  async get(id: string): Promise<AuthorResponse> {
    const { data } = await http.get<AuthorResponse>(`/authors/${id}`)
    return data
  },
  async create(payload: AuthorUpsertRequest): Promise<AuthorResponse> {
    const { data } = await http.post<AuthorResponse>('/authors', payload)
    return data
  },
  async update(id: string, payload: AuthorUpsertRequest): Promise<AuthorResponse> {
    const { data } = await http.put<AuthorResponse>(`/authors/${id}`, payload)
    return data
  },
  async remove(id: string): Promise<void> {
    await http.delete(`/authors/${id}`)
  },
}

export const publishersApi = {
  async search(query: CatalogNameQuery = {}): Promise<PageResponse<PublisherResponse>> {
    const { data } = await http.get<PageResponse<PublisherResponse>>('/publishers', {
      params: cleanParams(query),
    })
    return data
  },
  async get(id: string): Promise<PublisherResponse> {
    const { data } = await http.get<PublisherResponse>(`/publishers/${id}`)
    return data
  },
  async create(payload: PublisherUpsertRequest): Promise<PublisherResponse> {
    const { data } = await http.post<PublisherResponse>('/publishers', payload)
    return data
  },
  async update(id: string, payload: PublisherUpsertRequest): Promise<PublisherResponse> {
    const { data } = await http.put<PublisherResponse>(`/publishers/${id}`, payload)
    return data
  },
  async remove(id: string): Promise<void> {
    await http.delete(`/publishers/${id}`)
  },
}
