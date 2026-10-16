<script setup lang="ts">
import { ref } from 'vue'
import {
  ElAlert,
  ElButton,
  ElCheckbox,
  ElTag,
  ElEmpty,
  ElForm,
  ElFormItem,
  ElInput,
  ElSkeleton,
  type FormInstance,
  type FormRules,
} from 'element-plus'
import { storeToRefs } from 'pinia'
import { useSessionStore } from '../../stores/session'
import { useAddresses } from './useAddresses'
const { currentUser } = storeToRefs(useSessionStore())
const {
  addressList,
  addressFormTitle,
  addressLoading,
  addressError,
  addressNotice,
  addressAction,
  addressFormOpen,
  addressForm,
  loadAddresses,
  closeAddressForm,
  openNewAddressForm,
  openEditAddressForm,
  submitAddress,
  removeAddress,
  makeDefault,
} = useAddresses()

const form = ref<FormInstance>()
const rules: FormRules = {
  recipientName: [
    {
      required: true,
      min: 1,
      max: 30,
      whitespace: true,
      message: '收件人长度须为 1～30 个字符。',
      trigger: 'blur',
    },
  ],
  phone: [{ required: true, pattern: /^[0-9]{11}$/, message: '联系电话必须为 11 位数字。', trigger: 'blur' }],
  addressText: [
    {
      required: true,
      min: 1,
      max: 200,
      whitespace: true,
      message: '完整地址长度须为 1～200 个字符。',
      trigger: 'blur',
    },
  ],
}
async function save() {
  if (await form.value?.validate().catch(() => false)) await submitAddress()
}
</script>
<template>
  <section class="address-panel" aria-labelledby="address-title">
    <div class="section-heading address-heading">
      <div>
        <p class="eyebrow">SHIPPING ADDRESS</p>
        <h2 id="address-title">收货地址</h2>
      </div>
      <ElButton
        v-if="currentUser && !addressFormOpen"
        type="primary"
        :disabled="Boolean(addressAction)"
        @click="openNewAddressForm"
        >新增地址</ElButton
      >
    </div>
    <ElSkeleton
      v-if="addressLoading && !addressList.length"
      :rows="3"
      animated
      aria-label="正在读取收货地址"
    />
    <template v-else>
      <ElForm
        v-if="addressFormOpen"
        ref="form"
        :model="addressForm"
        :rules="rules"
        label-position="top"
        class="address-form"
        :disabled="Boolean(addressAction)"
        @submit.prevent="save"
      >
        <div class="address-form-heading">
          <h3>{{ addressFormTitle }}</h3>
          <ElButton text @click="closeAddressForm">取消</ElButton>
        </div>
        <ElFormItem label="收件人" prop="recipientName"
          ><ElInput v-model.trim="addressForm.recipientName" maxlength="30" autocomplete="name"
        /></ElFormItem>
        <ElFormItem label="联系电话" prop="phone"
          ><ElInput v-model.trim="addressForm.phone" type="tel" maxlength="11" autocomplete="tel"
        /></ElFormItem>
        <ElFormItem label="完整地址" prop="addressText" class="address-detail-field"
          ><ElInput v-model.trim="addressForm.addressText" maxlength="200" autocomplete="street-address"
        /></ElFormItem>
        <div class="address-form-actions">
          <ElCheckbox v-model="addressForm.isDefault">设为默认收货地址</ElCheckbox>
          <ElButton type="primary" native-type="submit" :loading="addressAction.startsWith('save:')"
            >保存地址</ElButton
          >
        </div>
      </ElForm>
      <div v-if="addressList.length" class="address-list">
        <article v-for="address in addressList" :key="address.id" class="address-card">
          <div class="address-card-main">
            <div class="address-card-heading">
              <div>
                <strong>{{ address.recipientName }}</strong
                ><span>{{ address.phone }}</span>
              </div>
              <ElTag v-if="address.isDefault" class="address-default-badge" size="small">默认地址</ElTag>
            </div>
            <p class="address-line">{{ address.addressText }}</p>
          </div>
          <div class="address-actions">
            <ElButton
              v-if="!address.isDefault"
              text
              :disabled="Boolean(addressAction)"
              :loading="addressAction === `default:${address.id}`"
              @click="makeDefault(address)"
              >设为默认</ElButton
            >
            <ElButton text :disabled="Boolean(addressAction)" @click="openEditAddressForm(address)"
              >编辑</ElButton
            >
            <ElButton
              text
              type="danger"
              :disabled="Boolean(addressAction)"
              :loading="addressAction === `delete:${address.id}`"
              @click="removeAddress(address)"
              >删除</ElButton
            >
          </div>
        </article>
      </div>
      <ElEmpty v-else-if="!addressFormOpen && !addressError" description="还没有收货地址" :image-size="72"
        ><ElButton @click="openNewAddressForm">新增地址</ElButton></ElEmpty
      >
    </template>
    <ElAlert v-if="addressError" :title="addressError" type="error" show-icon :closable="false"
      ><ElButton v-if="!addressList.length && !addressFormOpen" text @click="loadAddresses()"
        >重新读取地址</ElButton
      ></ElAlert
    >
    <ElAlert v-if="addressNotice" :title="addressNotice" type="success" show-icon :closable="false" />
  </section>
</template>
