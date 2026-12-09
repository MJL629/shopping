<!-- AI 辅助实现（Codex、ZCode）。订单管理：按订单号与状态检索全部订单，并对已付款的订单发货。 -->
<script setup>
import { ref, computed } from "vue";
import { request } from "../../lib/api";
import { money, statuses, time } from "../../lib/shop";
import { pageCount } from "../../lib/pagination";
import PaginationBar from "../PaginationBar.vue";
import PaymentRecord from "../PaymentRecord.vue";
import ProductImage from "../ProductImage.vue";
import StateBlock from "../StateBlock.vue";
import ShipDialog from "./ShipDialog.vue";

const SIZE = 10;
const orders = ref([]),
  loading = ref(true),
  error = ref(""),
  orderKeyword = ref(""),
  orderStatus = ref(""),
  page = ref(1),
  total = ref(0);
const pages = computed(() => pageCount(total.value, SIZE));
const shippingDialog = ref(null);

async function load() {
  loading.value = true;
  error.value = "";
  try {
    const data = await request(
      "/admin/orders?" +
        new URLSearchParams({
          status: orderStatus.value,
          keyword: orderKeyword.value,
          page: page.value,
          size: SIZE,
        }),
    );
    orders.value = data.items;
    total.value = data.total;
  } catch (e) {
    error.value = e.message;
  } finally {
    loading.value = false;
  }
}
function search() {
  page.value = 1;
  load();
}
function changePage(value) {
  page.value = value;
  load();
}
// 切换到本标签页时回到第一页；“刷新数据”保留当前的检索条件与页码。
defineExpose({ reload: search, refresh: load });
</script>
<template>
  <div>
    <StateBlock
      :loading="loading"
      text="正在整理店铺数据…"
      :error="error"
      @retry="load"
    />
    <section v-if="!loading && !error">
      <div class="admin-toolbar">
        <form class="search" @submit.prevent="search">
          <label class="sr-only" for="order-search">按订单号查询</label
          ><input
            id="order-search"
            v-model="orderKeyword"
            maxlength="80"
            placeholder="输入完整或部分订单号"
          /><button>查询 ↗</button>
        </form>
        <label class="select-label"
          >订单状态<select v-model="orderStatus" @change="search">
            <option value="">全部状态</option>
            <option v-for="(name, key) in statuses" :key="key" :value="key">
              {{ name }}
            </option>
          </select></label
        ><span class="muted">共 {{ total }} 笔订单</span>
      </div>
      <div class="order-list">
        <article v-for="order in orders" :key="order.id" class="order-card">
          <div class="order-top">
            <div>
              <strong>{{ order.orderNumber }}</strong><span
                v-if="order.sample"
                class="sample-badge"
                >预置演示</span
              ><span class="muted"
                >{{ time(order.createdAt) }} · {{ order.recipientName }}</span
              >
            </div>
            <span class="status-badge" :class="order.status">{{
              statuses[order.status]
            }}</span>
          </div>
          <div class="admin-order-items">
            <div v-for="item in order.items" :key="item.productId">
              <ProductImage :src="item.imageUrl" :alt="item.productName" /><span
                >{{ item.productName }} × {{ item.quantity }}</span
              >
            </div>
          </div>
          <div class="order-delivery">
            <p>{{ order.recipientPhone }} · {{ order.shippingAddress }}</p>
            <p>{{ order.recipientEmail }}</p>
            <p v-if="order.trackingNumber">
              演示物流 {{ order.trackingNumber }}
            </p>
            <PaymentRecord :payment="order.payment" />
          </div>
          <div class="order-bottom">
            <strong>¥{{ money(order.totalAmount) }}</strong
            ><button
              v-if="order.status === 'PAID'"
              class="primary"
              @click="shippingDialog.open(order)"
            >
              发货并通知 ↗</button
            ><span v-else class="muted">{{
              order.status === "PENDING_PAYMENT"
                ? "等待顾客完成演示付款"
                : "当前无需发货操作"
            }}</span>
          </div>
        </article>
        <div v-if="!orders.length" class="empty-card">
          <h2>当前没有这个状态的订单。</h2>
        </div>
      </div>
    </section>
    <PaginationBar
      v-if="!loading && !error && pages > 1"
      :page="page"
      :pages="pages"
      @change="changePage"
    />
    <ShipDialog ref="shippingDialog" @shipped="load" />
  </div>
</template>
