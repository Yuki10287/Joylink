<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { useSessionStore } from '../../stores/session'
import { useAddresses } from './useAddresses'
const { currentUser } = storeToRefs(useSessionStore())
const { addressList, addressFormTitle, addressLoading, addressError, addressNotice, addressAction, addressFormOpen, addressForm, loadAddresses, closeAddressForm, openNewAddressForm, openEditAddressForm, submitAddress, removeAddress } = useAddresses()
</script>
<template>
    <section class="address-panel" aria-labelledby="address-title">
      <div class="section-heading address-heading">
        <div>
          <p class="eyebrow">SHIPPING ADDRESS</p>
          <h2 id="address-title">收货地址</h2>
        </div>
        <button
          v-if="currentUser && !addressFormOpen"
          class="primary-button address-add-button"
          type="button"
          :disabled="Boolean(addressAction)"
          @click="openNewAddressForm"
        >
          新增地址
        </button>
        <p v-else-if="!currentUser" class="section-hint">登录后管理收货信息</p>
      </div>

      <div v-if="!currentUser" class="address-guest">
        <p class="state-title">登录后保存收货地址</p>
        <p>下单时可以从已保存的地址中选择寄送位置。</p>
      </div>

      <div v-else-if="addressLoading && !addressList.length" class="address-state" role="status">
        正在读取收货地址…
      </div>

      <div v-else-if="addressError && !addressList.length && !addressFormOpen" class="address-state address-error" role="alert">
        <p>{{ addressError }}</p>
        <button class="secondary-button" type="button" @click="loadAddresses()">再试一次</button>
      </div>

      <template v-else>
        <form v-if="addressFormOpen" class="address-form" novalidate @submit.prevent="submitAddress">
          <div class="address-form-heading">
            <h3>{{ addressFormTitle }}</h3>
            <button class="text-button" type="button" :disabled="Boolean(addressAction)" @click="closeAddressForm">
              取消
            </button>
          </div>

          <label>
            <span>收件人</span>
            <input v-model="addressForm.recipientName" type="text" maxlength="30" autocomplete="name" required />
          </label>
          <label>
            <span>联系电话</span>
            <input v-model="addressForm.phone" type="tel" maxlength="11" autocomplete="tel" required />
          </label>
          <label class="address-detail-field">
            <span>完整地址</span>
            <input v-model="addressForm.addressText" type="text" maxlength="200" autocomplete="street-address" required />
          </label>
          <div class="address-form-actions">
            <button class="primary-button" type="submit" :disabled="Boolean(addressAction)">
              {{ addressAction.startsWith('save:') ? '保存中…' : '保存地址' }}
            </button>
          </div>
        </form>

        <div v-if="addressList.length" class="address-list">
          <article v-for="address in addressList" :key="address.id" class="address-card">
            <div class="address-card-main">
              <div class="address-card-heading">
                <div>
                  <strong>{{ address.recipientName }}</strong>
                  <span>{{ address.phone }}</span>
                </div>
              </div>
              <p class="address-line">
                {{ address.addressText }}
              </p>
            </div>
            <div class="address-actions">
              <button
                class="text-button"
                type="button"
                :disabled="Boolean(addressAction)"
                @click="openEditAddressForm(address)"
              >
                编辑
              </button>
              <button
                class="address-delete-button"
                type="button"
                :disabled="Boolean(addressAction)"
                @click="removeAddress(address)"
              >
                {{ addressAction === `delete:${address.id}` ? '删除中…' : '删除' }}
              </button>
            </div>
          </article>
        </div>

        <div v-else-if="!addressFormOpen" class="address-empty">
          <p class="state-title">还没有收货地址</p>
          <p>新增一个地址，结算时就能快速选择。</p>
          <button class="secondary-button" type="button" @click="openNewAddressForm">新增地址</button>
        </div>
      </template>

      <p v-if="addressError && (addressList.length || addressFormOpen)" class="address-message address-error" role="alert">
        {{ addressError }}
      </p>
      <p v-if="addressNotice" class="address-message address-success" role="status">{{ addressNotice }}</p>
    </section>


</template>
