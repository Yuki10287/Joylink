import { computed, onActivated, reactive, ref, watch } from 'vue'
import { createAddress, updateAddress, deleteAddress, fetchAddresses, setDefaultAddress } from '../../api/address'
import { isCancelled } from '../../api/http'
import type { Address, AddressInput, Id } from '../../domain/types'
import { useSessionStore } from '../../stores/session'
import { useSessionScope } from '../../shared/sessionScope'
import { addressErrorMessage } from '../../shared/errors'
export function useAddresses() {
 const session = useSessionStore()
 const addresses = ref<Address[]>([])
 const addressLoading = ref(false), addressError = ref(''), addressNotice = ref(''), addressAction = ref('')
 const addressFormOpen = ref(false), addressEditingId = ref<Id | null>(null)
 const addressForm = reactive(createEmptyAddressForm())
 const selectedAddressId = ref('')
 const addressList = computed(() => addresses.value)
 const addressFormTitle = computed(() => addressEditingId.value ? '编辑收货地址' : '新增收货地址')
 const selectedAddress = computed(() => addressList.value.find(address => String(address.id) === selectedAddressId.value) ?? null)
 function reset() { addresses.value = []; selectedAddressId.value = ''; addressLoading.value = false; addressAction.value = ''; clearAddressMessages(); closeAddressForm() }
 const scope = useSessionScope(reset)
 let listRequest: ReturnType<typeof scope.request> | undefined
function createEmptyAddressForm() {
  return {
    receiverName: '',
    phone: '',
    province: '',
    city: '',
    district: '',
    detail: '',
    postalCode: '',
    isDefault: false,
  }
}
function syncSelectedAddress() {
  const current = addressList.value.find((address) => String(address.id) === String(selectedAddressId.value))
  if (current) {
    return
  }
  const preferred = addressList.value.find((address) => address.isDefault) || addressList.value[0]
  selectedAddressId.value = preferred ? String(preferred.id) : ''
}
function clearAddressMessages() {
  addressError.value = ''
  addressNotice.value = ''
}
function resetAddressForm() {
  Object.assign(addressForm, createEmptyAddressForm())
  addressEditingId.value = null
}
function closeAddressForm() {
  addressFormOpen.value = false
  resetAddressForm()
}
function openNewAddressForm() {
  clearAddressMessages()
  resetAddressForm()
  addressFormOpen.value = true
}
function openEditAddressForm(address: Address) {
  clearAddressMessages()
  Object.assign(addressForm, {
    receiverName: address.receiverName || '',
    phone: address.phone || '',
    province: address.province || '',
    city: address.city || '',
    district: address.district || '',
    detail: address.detail || '',
    postalCode: address.postalCode || '',
    isDefault: Boolean(address.isDefault),
  })
  addressEditingId.value = address.id
  addressFormOpen.value = true
}
function validateAddressForm() {
  const fields: [keyof typeof addressForm, string, number][] = [
    ['receiverName', '收件人', 50],
    ['phone', '联系电话', 30],
    ['province', '省份', 50],
    ['city', '城市', 50],
    ['district', '区/县', 50],
    ['detail', '详细地址', 255],
  ]
  for (const [key, label, maxLength] of fields) {
    const value = String(addressForm[key] || '').trim()
    if (!value) {
      return `请输入${label}。`
    }
    if (value.length > maxLength) {
      return `${label}不能超过 ${maxLength} 个字符。`
    }
  }
  if (String(addressForm.postalCode || '').trim().length > 20) {
    return '邮政编码不能超过 20 个字符。'
  }
  return ''
}
function addressPayload(): AddressInput {
  return {
    receiverName: addressForm.receiverName.trim(),
    phone: addressForm.phone.trim(),
    province: addressForm.province.trim(),
    city: addressForm.city.trim(),
    district: addressForm.district.trim(),
    detail: addressForm.detail.trim(),
    postalCode: addressForm.postalCode.trim() || null,
    isDefault: Boolean(addressForm.isDefault),
  }
}
 async function loadAddresses({ silent = false } = {}) {
  if (!session.currentUser) { reset(); if (!silent) addressNotice.value = '请先登录后管理收货地址。'; return }
  listRequest?.abort()
  const request = scope.request(); listRequest = request
  addressLoading.value = true
  if (!silent) addressError.value = ''
  try {
   const result = await fetchAddresses(request.signal)
   if (request.valid()) { addresses.value = result; syncSelectedAddress() }
  } catch (cause) {
   if (request.valid() && !isCancelled(cause)) { addresses.value = []; selectedAddressId.value = ''; addressError.value = addressErrorMessage(cause) }
  } finally { request.done(); if (request.valid() && listRequest === request) addressLoading.value = false }
 }
 async function mutate(action: string, task: (signal: AbortSignal) => Promise<unknown>, notice: string) {
  if (!session.currentUser || addressAction.value) return
  clearAddressMessages()
  listRequest?.abort()
  addressLoading.value = false
  const request = scope.request(); addressAction.value = action
  try {
   await task(request.signal)
   if (request.valid()) { addressNotice.value = notice; closeAddressForm(); await loadAddresses({ silent: true }) }
  } catch (cause) { if (request.valid() && !isCancelled(cause)) addressError.value = addressErrorMessage(cause) }
  finally { request.done(); if (request.valid()) addressAction.value = '' }
 }
 async function submitAddress() {
  clearAddressMessages()
  const validationError = validateAddressForm()
  if (validationError) { addressError.value = validationError; return }
  const id = addressEditingId.value, payload = addressPayload()
  await mutate(id ? 'save:' + id : 'save:new', signal => id ? updateAddress(id, payload, signal) : createAddress(payload, signal), id ? '收货地址已更新。' : '收货地址已添加。')
 }
 async function makeAddressDefault(address: Address) { if (!address.isDefault) await mutate('default:' + address.id, signal => setDefaultAddress(address.id, signal), '默认收货地址已更新。') }
 async function removeAddress(address: Address) { await mutate('delete:' + address.id, signal => deleteAddress(address.id, signal), '收货地址已删除。') }
 watch(() => session.identity, () => { if (session.currentUser) void loadAddresses({ silent: true }) }, { immediate: true })
 onActivated(() => { if (session.currentUser && !addressAction.value) void loadAddresses({ silent: true }) })
 return { addressList, addressFormTitle, addressLoading, addressError, addressNotice, addressAction, addressFormOpen, addressForm, selectedAddressId, selectedAddress, loadAddresses, closeAddressForm, openNewAddressForm, openEditAddressForm, submitAddress, makeAddressDefault, removeAddress }
}
