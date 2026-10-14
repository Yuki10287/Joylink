import { ApiError, asError, isCancelled } from '../api/http'
import { ErrorCode } from '../domain/enums'
export function errorInfo(cause: unknown): ApiError {
 if (cause instanceof ApiError) return cause
 const error = new ApiError(0, undefined, asError(cause).message)
 if (isCancelled(cause)) error.name = 'AbortError'
 return error
}
export function cartErrorMessage(cause: unknown) {
  const error = asError(cause)
  if (error instanceof ApiError) {
    if (error.code === ErrorCode.AUTHENTICATION_REQUIRED || error.status === 401) {
      return '请先登录后使用租赁车。'
    }
    if (error.code === ErrorCode.GAME_NOT_RENTABLE) {
      return '该游戏当前不可加入租赁车。'
    }
    if (error.code === ErrorCode.CART_ITEM_ALREADY_EXISTS) {
      return '该游戏已在租赁车中。'
    }
    if (error.code === ErrorCode.CART_ITEM_NOT_FOUND) {
      return '该游戏已经不在租赁车中。'
    }
    if (error.code === ErrorCode.INVALID_CART_REQUEST || error.status === 400) {
      return '租赁车参数不符合要求，请重试。'
    }
    return error.message
  }
  return error?.message || '租赁车暂时无法使用，请稍后重试。'
}

export function addressErrorMessage(cause: unknown) {
  const error = asError(cause)
  if (error instanceof ApiError) {
    if (error.code === ErrorCode.AUTHENTICATION_REQUIRED || error.status === 401) {
      return '请先登录后管理收货地址。'
    }
    if (error.code === ErrorCode.INVALID_ADDRESS_REQUEST || error.status === 400) {
      return '地址信息不符合要求，请检查后重试。'
    }
    if (error.code === ErrorCode.ADDRESS_NOT_FOUND || error.status === 404) {
      return '该收货地址不存在，可能已被删除。'
    }
    return error.message
  }
  return error?.message || '收货地址暂时无法使用，请稍后重试。'
}

export function orderErrorMessage(cause: unknown) {
  const error = asError(cause)
  if (error instanceof ApiError) {
    if (error.code === ErrorCode.RECEIPT_STATE_CONFLICT) {
      return '订单状态已变化，当前不能确认收货，请刷新订单核对。'
    }
    if (error.code === ErrorCode.AUTHENTICATION_REQUIRED || error.status === 401) {
      return '请先登录后查看订单。'
    }
    if (error.code === ErrorCode.INVALID_ORDER_REQUEST || error.status === 400) {
      return '下单参数不符合要求，请重新选择收货地址。'
    }
    if (error.code === ErrorCode.ADDRESS_NOT_FOUND) {
      return '所选收货地址不存在，请重新选择。'
    }
    if (error.code === ErrorCode.EMPTY_CART) {
      return '租赁车为空，请先加入想租的卡带。'
    }
    if (error.code === ErrorCode.GAME_NOT_RENTABLE) {
      return '租赁车中有卡带已不可租，请刷新租赁车后重试。'
    }
    if (error.code === ErrorCode.ORDER_NOT_FOUND || error.status === 404) {
      return '该订单不存在，可能已被移除。'
    }
    return error.message
  }
  return error?.message || '订单暂时无法处理，请稍后重试。'
}

export function paymentErrorMessage(cause: unknown) {
  const error = asError(cause)
  if (error instanceof ApiError) {
    if (error.code === ErrorCode.AUTHENTICATION_REQUIRED || error.status === 401) {
      return '登录状态已失效，请重新登录后支付。'
    }
    if (error.code === ErrorCode.INSUFFICIENT_STOCK) {
      return '库存不足，订单仍为待支付；补充库存后可以再次尝试。'
    }
    if (error.code === ErrorCode.PAYMENT_REQUEST_CONFLICT) {
      return '支付请求发生冲突，请重新点击模拟支付以获取当前请求号。'
    }
    if (error.code === ErrorCode.PAYMENT_ORDER_STATE_CONFLICT) {
      return '订单状态已经变化，请刷新订单列表。'
    }
    if (error.code === ErrorCode.ORDER_NOT_FOUND || error.status === 404) {
      return '该订单不存在，可能已被移除。'
    }
    if (error.code === ErrorCode.INVALID_PAYMENT_REQUEST || error.status === 400) {
      return '支付请求参数不符合要求，请重试。'
    }
    return error.message
  }
  return error?.message || '模拟支付暂时无法完成，请稍后重试。'
}

export function authErrorMessage(cause: unknown) {
  const error = asError(cause)
  if (error instanceof ApiError) {
    if (error.code === ErrorCode.EMAIL_ALREADY_REGISTERED) {
      return '该邮箱已注册，可以直接登录。'
    }
    if (error.code === ErrorCode.INVALID_CREDENTIALS || error.status === 401) {
      return '邮箱或密码错误。'
    }
    if (error.code === ErrorCode.INVALID_REQUEST || error.status === 400) {
      return '提交的信息不符合要求，请检查后重试。'
    }
    return error.message
  }
  return error?.message || '认证请求暂时无法完成，请稍后重试。'
}
