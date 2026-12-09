<!-- AI 辅助实现（Codex、ZCode）。商品目录管理：搜索、分页、新增、编辑、下架与重新上架。 -->
<script setup>
import { ref, computed } from "vue";
import { request } from "../../lib/api";
import { notify, money } from "../../lib/shop";
import { pageCount } from "../../lib/pagination";
import { useAction } from "../../lib/action";
import PaginationBar from "../PaginationBar.vue";
import ProductImage from "../ProductImage.vue";
import StateBlock from "../StateBlock.vue";
import ProductEditorDialog from "./ProductEditorDialog.vue";

const SIZE = 12;
const products = ref([]),
  loading = ref(true),
  error = ref(""),
  keyword = ref(""),
  page = ref(1),
  total = ref(0);
const pages = computed(() => pageCount(total.value, SIZE));
const { busy, run } = useAction();
const editor = ref(null),
  removeDialog = ref(null),
  removing = ref(null);

async function load() {
  loading.value = true;
  error.value = "";
  try {
    const data = await request(
      "/admin/products?" +
        new URLSearchParams({
          keyword: keyword.value,
          page: page.value,
          size: SIZE,
        }),
    );
    products.value = data.items;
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
function askRemove(product) {
  removing.value = product;
  removeDialog.value.showModal();
}
async function restore(product) {
  const restored = await run(() =>
    request("/admin/products/" + product.id + "/restore", {
      method: "POST",
    }),
  );
  if (!restored) return;
  notify("商品已重新上架。");
  await load();
}
async function remove(product) {
  const removed = await run(() =>
    request("/admin/products/" + product.id, { method: "DELETE" }),
  );
  if (!removed) return;
  notify("商品已下架，历史订单资料保留。");
  removeDialog.value.close();
  await load();
}
// 切换到本标签页时回到第一页；“刷新数据”保留当前的搜索词与页码。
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
          <label class="sr-only" for="admin-search">搜索商品目录</label
          ><input
            id="admin-search"
            v-model="keyword"
            placeholder="按商品名称搜索"
            maxlength="100"
          /><button>搜索 ↗</button>
        </form>
        <span class="muted">共 {{ total }} 件商品</span
        ><button class="primary" @click="editor.open(null)">添加商品 +</button>
      </div>
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>商品</th>
              <th>分类</th>
              <th>价格</th>
              <th>库存</th>
              <th>状态</th>
              <th>管理</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="product in products" :key="product.id">
              <td>
                <div class="table-product">
                  <ProductImage :src="product.imageUrl" :alt="product.name" />
                  <div>
                    <strong>{{ product.name }}</strong><small
                      >ID {{ product.id }}</small
                    >
                  </div>
                </div>
              </td>
              <td>{{ product.category }}</td>
              <td>¥{{ money(product.price) }}</td>
              <td>{{ product.stock }}</td>
              <td>
                <span
                  class="status-badge"
                  :class="product.active ? 'PAID' : 'CANCELLED'"
                  >{{ product.active ? "在售" : "已下架" }}</span
                >
              </td>
              <td>
                <div class="button-row">
                  <button class="text-button" @click="editor.open(product)">
                    编辑</button
                  ><button
                    v-if="product.active"
                    class="text-button danger"
                    :disabled="busy"
                    @click="askRemove(product)"
                  >
                    下架
                  </button>
                  <button
                    v-else
                    class="text-button"
                    :disabled="busy"
                    @click="restore(product)"
                  >
                    重新上架
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-if="!products.length" class="mini-empty">没有找到对应商品。</p>
      </div>
    </section>
    <PaginationBar
      v-if="!loading && !error && pages > 1"
      :page="page"
      :pages="pages"
      @change="changePage"
    />
    <ProductEditorDialog ref="editor" @saved="load" />
    <dialog
      ref="removeDialog"
      class="confirm-dialog"
      aria-labelledby="remove-title"
    >
      <h2 id="remove-title">确认下架这件商品？</h2>
      <p>{{ removing?.name }}</p>
      <p class="muted">
        下架后不再接受新加入购物袋，历史订单会保留，也可以重新上架。
      </p>
      <div class="button-row">
        <button
          class="secondary"
          :disabled="busy"
          @click="removeDialog.close()"
        >
          继续保留</button
        ><button class="primary" :disabled="busy" @click="remove(removing)">
          确认下架
        </button>
      </div>
    </dialog>
  </div>
</template>
