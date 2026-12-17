export interface ApiResponse<T> {
  success: boolean
  data: T
  timestamp: string
}

export interface ErrorDetail {
  code: string
  message: string
  details: unknown
}

export interface ErrorResponse {
  success: false
  error: ErrorDetail
  timestamp: string
}

export interface PageResponse<T> {
  items: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export class ApiClientError extends Error {
  readonly statusCode: number
  readonly code: string
  readonly details: unknown

  constructor(message: string, statusCode: number, code = 'API_ERROR', details: unknown = null) {
    super(message)
    this.name = 'ApiClientError'
    this.statusCode = statusCode
    this.code = code
    this.details = details
  }
}
