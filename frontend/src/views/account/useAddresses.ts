import { computed, onActivated, reactive, ref, watch } from 'vue'
import { createAddress, updateAddress, deleteAddress, fetchAddresses } from '../../api/address'
import { UserRole } from '../../domain/enums'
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
function createEmptyAddressForm() { return { recipientName: '', phone: '', addressText: '' } }
function syncSelectedAddress() {
  const current = addressList.value.find((address) => String(address.id) === String(selectedAddressId.value))
  if (current) {
    return
  }
  const preferred = addressList.value[0]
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
  Object.assign(addressForm, { recipientName: address.recipientName, phone: address.phone, addressText: address.addressText })
  addressEditingId.value = address.id
  addressFormOpen.value = true
}
function validateAddressForm() {
 if (!addressForm.recipientName.trim() || addressForm.recipientName.trim().length > 30) return '收件人长度须为 1～30 个字符。'
 if (!/^[0-9]{11}$/.test(addressForm.phone.trim())) return '联系电话必须为 11 位数字。'
 if (!addressForm.addressText.trim() || addressForm.addressText.trim().length > 200) return '完整地址长度须为 1～200 个字符。'
 return ''
}
function addressPayload(): AddressInput {
 return { recipientName: addressForm.recipientName.trim(), phone: addressForm.phone.trim(), addressText: addressForm.addressText.trim() }
}
 async function loadAddresses({ silent = false } = {}) {
  if (session.currentUser?.role !== UserRole.CUSTOMER) { reset(); if (!silent) addressNotice.value = '请先登录后管理收货地址。'; return }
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
 async function removeAddress(address: Address) { await mutate('delete:' + address.id, signal => deleteAddress(address.id, signal), '收货地址已删除。') }
 watch(() => session.identity, () => { if (session.currentUser?.role === UserRole.CUSTOMER) void loadAddresses({ silent: true }) }, { immediate: true })
 onActivated(() => { if (session.currentUser?.role === UserRole.CUSTOMER && !addressAction.value) void loadAddresses({ silent: true }) })
 return { addressList, addressFormTitle, addressLoading, addressError, addressNotice, addressAction, addressFormOpen, addressForm, selectedAddressId, selectedAddress, loadAddresses, closeAddressForm, openNewAddressForm, openEditAddressForm, submitAddress, removeAddress }
}
