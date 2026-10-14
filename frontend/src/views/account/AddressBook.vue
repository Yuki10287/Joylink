<script setup lang="ts">
import { storeToRefs } from 'pinia'
import { useSessionStore } from '../../stores/session'
import { useAddresses } from './useAddresses'
const { currentUser } = storeToRefs(useSessionStore())
const { addressList, addressFormTitle, addressLoading, addressError, addressNotice, addressAction, addressFormOpen, addressForm, loadAddresses, closeAddressForm, openNewAddressForm, openEditAddressForm, submitAddress, makeAddressDefault, removeAddress } = useAddresses()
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
            <input v-model="addressForm.receiverName" type="text" maxlength="50" autocomplete="name" required />
          </label>
          <label>
            <span>联系电话</span>
            <input v-model="addressForm.phone" type="tel" maxlength="30" autocomplete="tel" required />
          </label>
          <label>
            <span>省份</span>
            <input v-model="addressForm.province" type="text" maxlength="50" autocomplete="address-level1" required />
          </label>
          <label>
            <span>城市</span>
            <input v-model="addressForm.city" type="text" maxlength="50" autocomplete="address-level2" required />
          </label>
          <label>
            <span>区/县</span>
            <input v-model="addressForm.district" type="text" maxlength="50" autocomplete="address-level3" required />
          </label>
          <label>
            <span>邮政编码（可选）</span>
            <input v-model="addressForm.postalCode" type="text" maxlength="20" autocomplete="postal-code" />
          </label>
          <label class="address-detail-field">
            <span>详细地址</span>
            <input v-model="addressForm.detail" type="text" maxlength="255" autocomplete="street-address" required />
          </label>
          <label class="address-default-field">
            <input v-model="addressForm.isDefault" type="checkbox" />
            <span>设为默认地址</span>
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
                  <strong>{{ address.receiverName }}</strong>
                  <span>{{ address.phone }}</span>
                </div>
                <span v-if="address.isDefault" class="address-default-badge">默认</span>
              </div>
              <p class="address-line">
                {{ address.province }} {{ address.city }} {{ address.district }} {{ address.detail }}
                <span v-if="address.postalCode">（{{ address.postalCode }}）</span>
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
                v-if="!address.isDefault"
                class="text-button"
                type="button"
                :disabled="Boolean(addressAction)"
                @click="makeAddressDefault(address)"
              >
                {{ addressAction === `default:${address.id}` ? '设置中…' : '设为默认' }}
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
