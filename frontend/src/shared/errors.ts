import { ApiError, asError, isCancelled } from '../api/http'
export function errorInfo(cause: unknown): ApiError {
 if (cause instanceof ApiError) return cause
 const error = new ApiError(0, undefined, asError(cause).message)
 if (isCancelled(cause)) error.name = 'AbortError'
 return error
}
export function errorMessage(cause: unknown): string {
 const error = errorInfo(cause)
 return error.errors.length ? error.errors.map(detail => detail.message).join('；') : error.message
}
export const cartErrorMessage = errorMessage
export const addressErrorMessage = errorMessage
export const orderErrorMessage = errorMessage
export const paymentErrorMessage = errorMessage
export const authErrorMessage = errorMessage
