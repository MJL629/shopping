<!-- AI 辅助实现（Codex、ZCode）。店铺管理入口：四个标签页，各标签页的界面与操作在 components/admin 中。 -->
<script setup>
import { ref, onMounted } from "vue";
import OverviewPanel from "../components/admin/OverviewPanel.vue";
import ProductPanel from "../components/admin/ProductPanel.vue";
import OrderPanel from "../components/admin/OrderPanel.vue";
import MailPanel from "../components/admin/MailPanel.vue";

const TABS = [
  { id: "overview", name: "经营概览" },
  { id: "products", name: "商品目录" },
  { id: "orders", name: "订单管理" },
  { id: "mail", name: "发货邮件" },
];
const tab = ref("overview");
const overview = ref(null),
  products = ref(null),
  orders = ref(null),
  mail = ref(null);
const panels = { overview, products, orders, mail };

// 四个面板始终挂载，只是隐藏未选中的那个：切换标签页时各自的筛选条件不会丢失。
// 每个面板对外提供 reload（回到第一页重新读取）与 refresh（保留条件重新读取）。
function selectTab(id) {
  tab.value = id;
  panels[id].value?.reload();
}
function refresh() {
  panels[tab.value].value?.refresh();
}
onMounted(() => refresh());
</script>
<template>
  <section class="page-intro admin-intro">
    <div>
      <span class="kicker">BEHIND THE EVERYDAY JOY</span>
      <h1>拾光工作台</h1>
      <p>照顾每一件小物，也照顾每一份喜欢。</p>
    </div>
    <button class="secondary" @click="refresh">刷新数据 ↻</button>
  </section>
  <div class="admin-tabs">
    <button
      v-for="item in TABS"
      :key="item.id"
      :class="{ active: tab === item.id }"
      @click="selectTab(item.id)"
    >
      {{ item.name }}
    </button>
  </div>
  <OverviewPanel v-show="tab === 'overview'" ref="overview" />
  <ProductPanel v-show="tab === 'products'" ref="products" />
  <OrderPanel v-show="tab === 'orders'" ref="orders" />
  <MailPanel v-show="tab === 'mail'" ref="mail" />
</template>
