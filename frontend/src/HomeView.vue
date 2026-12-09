<!-- AI-assisted implementation with Codex. Product content is loaded from Spring Boot/MySQL. -->
<script setup>
import { ref, computed, onMounted, onBeforeUnmount, nextTick } from "vue";
import { addToCart, shop } from "./lib/shop";
import { parseCatalogState, catalogHash } from "./lib/catalog-state";
const initialState = window.location.hash.includes("?")
  ? parseCatalogState(window.location.hash)
  : shop.catalogState;
async function addSelected() {
  dialog.value.close();
  await addToCart(selected.value.id);
}
const items = ref([]),
  categories = ref([]),
  total = ref(0),
  page = ref(initialState.page);
const keyword = ref(initialState.keyword),
  sort = ref(initialState.sort),
  category = ref(initialState.category),
  loading = ref(false),
  error = ref("");
const selected = ref(null),
  currentImage = ref(""),
  dialog = ref(null),
  detailError = ref("");
const size = 9,
  pages = computed(() => Math.max(1, Math.ceil(total.value / size)));
let listRequest, detailRequest;
function parseList(value) {
  try {
    const parsed = JSON.parse(value || "[]");
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}
const gallery = computed(() =>
  selected.value
    ? [
        ...new Set([
          selected.value.imageUrl,
          ...parseList(selected.value.galleryJson),
        ]),
      ]
    : [],
);
const specifications = computed(() =>
  parseList(selected.value?.specificationsJson),
);
async function readJson(url, signal) {
  const response = await fetch(url, { signal });
  if (!response.ok)
    throw new Error(
      response.status === 404
        ? "商品已下架或不存在，请刷新列表。"
        : "暂时无法读取商品，请稍后重试。",
    );
  return response.json();
}
function remember() {
  shop.catalogState = {
    keyword: keyword.value,
    category: category.value,
    sort: sort.value,
    page: page.value,
    scrollY: window.scrollY,
  };
  window.history.replaceState(null, "", catalogHash(shop.catalogState));
}
async function loadProducts(scrollToList = false) {
  remember();
  listRequest?.abort();
  const request = new AbortController();
  listRequest = request;
  loading.value = true;
  error.value = "";
  try {
    const query = new URLSearchParams({
      keyword: keyword.value.trim(),
      category: category.value,
      sort: sort.value,
      page: page.value,
      size,
    });
    const data = await readJson("/api/products?" + query, request.signal);
    items.value = data.items;
    total.value = data.total;
  } catch (e) {
    if (e.name !== "AbortError") {
      error.value = e.message;
      items.value = [];
      total.value = 0;
    }
  } finally {
    if (listRequest === request) loading.value = false;
  }
  if (listRequest === request && !error.value && scrollToList) {
    await nextTick();
    document
      .getElementById("collection")
      ?.scrollIntoView({ behavior: "smooth", block: "start" });
  }
}
function search() {
  page.value = 1;
  loadProducts(true);
}
function chooseCategory(value) {
  category.value = value;
  search();
}
function changePage(value) {
  page.value = value;
  loadProducts(true);
}
function reset() {
  keyword.value = "";
  category.value = "";
  search();
}
async function showProduct(id) {
  detailRequest?.abort();
  const request = new AbortController();
  detailRequest = request;
  detailError.value = "";
  try {
    selected.value = await readJson("/api/products/" + id, request.signal);
    currentImage.value = selected.value.imageUrl;
    await nextTick();
    if (!dialog.value.open) dialog.value.showModal();
  } catch (e) {
    if (e.name !== "AbortError") detailError.value = e.message;
  }
}
onMounted(async () => {
  const restoreY = initialState.scrollY || 0;
  await loadProducts();
  await nextTick();
  window.scrollTo({ top: restoreY, behavior: "instant" });
  try {
    categories.value = await readJson("/api/categories");
  } catch {
    /* List remains searchable when category loading fails. */
  }
});
onBeforeUnmount(() => {
  shop.catalogState.scrollY = window.scrollY;
  listRequest?.abort();
  detailRequest?.abort();
});
const money = (value) => Number(value).toFixed(2);
</script>

<template>
  <div class="home-page">
    <section class="hero" aria-labelledby="hero-title">
      <div>
        <span class="kicker">A LITTLE JOY, EVERY DAY</span>
        <h1 id="hero-title">把日常，<br />过成喜欢的样子。</h1>
        <p>
          书写、阅读、轻装出发。<br />为学习与生活，挑选顺手又喜欢的日常好物。
        </p>
        <a class="browse" href="#collection">发现日常选物 <span>↓</span></a>
      </div>
      <div class="hero-art">
        <span class="art-label">THE EVERYDAY EDIT</span
        ><img src="/images/notebook.svg" alt="山野随行笔记本原创插画" />
        <div class="art-caption">
          <span>01 / 山野随行</span><span>记录每一个小小灵感</span>
        </div>
      </div>
    </section>
    <section id="collection" aria-labelledby="collection-title">
      <div class="collection-heading">
        <div>
          <span class="kicker">CURATED FOR YOUR CAMPUS DAYS</span>
          <h2 id="collection-title">
            日常选物 <small>/ {{ String(total).padStart(2, "0") }}</small>
          </h2>
        </div>
        <form class="search" @submit.prevent="search">
          <label class="sr-only" for="keyword">搜索商品</label
          ><input
            id="keyword"
            v-model="keyword"
            maxlength="100"
            placeholder="找一本笔记，或一点灵感…"
            type="search"
          /><button type="submit">
            搜索 <span aria-hidden="true">↗</span>
          </button>
        </form>
      </div>
      <div class="collection-tools">
        <div class="filters" aria-label="商品分类">
          <button :aria-pressed="category === ''" @click="chooseCategory('')">
            全部</button
          ><button
            v-for="item in categories"
            :key="item"
            :aria-pressed="category === item"
            @click="chooseCategory(item)"
          >
            {{ item }}
          </button>
        </div>
        <label class="sort-control"
          ><span class="sr-only">商品排序</span
          ><select v-model="sort" @change="search">
            <option value="featured">默认推荐</option>
            <option value="price_asc">价格从低到高</option>
            <option value="price_desc">价格从高到低</option>
            <option value="newest">最新上架</option>
          </select></label
        >
      </div>
      <div aria-live="polite" :aria-busy="loading">
        <p v-if="loading" class="state">正在寻找日常好物…</p>
        <div v-else-if="error" class="state" role="alert">
          <p>{{ error }}</p>
          <button @click="loadProducts">重新加载</button>
        </div>
        <div v-else-if="!items.length" class="state">
          <h3>暂时没有找到这件小物</h3>
          <p>试试其他关键词，或者看看全部选物。</p>
          <button @click="reset">查看全部商品</button>
        </div>
        <div v-else class="grid">
          <article v-for="product in items" :key="product.id">
            <button
              class="picture"
              :aria-label="'查看' + product.name"
              @click="showProduct(product.id)"
            >
              <img
                :class="{
                  'study-cover': product.sourceType === 'OPEN_LIBRARY',
                  'catalog-image': ['DUMMYJSON', 'MERCHANT_CATALOG'].includes(
                    product.sourceType,
                  ),
                }"
                :src="product.imageUrl"
                :alt="product.name + '商品图片'"
                loading="lazy"
                @error="
                  (event) => (event.target.src = '/images/book-fallback.svg')
                "
              /><span v-if="product.stock === 0" class="sold-out"
                >暂时售罄</span
              >
            </button>
            <div class="meta">
              <span>{{ product.category }}</span><span>{{
                product.tagline
              }}</span>
            </div>
            <div class="product-line">
              <h3>{{ product.name }}</h3>
              <span class="price">¥{{ money(product.price) }}</span>
            </div>
            <button class="detail-link" @click="showProduct(product.id)">
              看看这件小物 <span aria-hidden="true">↗</span>
            </button>
          </article>
        </div>
      </div>
      <p v-if="detailError" role="alert" class="inline-error">
        {{ detailError }}
      </p>
      <div v-if="pages > 1 && !loading && !error" class="pagination">
        <button :disabled="page <= 1" @click="changePage(page - 1)">
          上一页</button
        ><span>{{ page }} / {{ pages }}</span
        ><button :disabled="page >= pages" @click="changePage(page + 1)">
          下一页
        </button>
      </div>
    </section>
    <section class="story">
      <span class="story-mark" aria-hidden="true">✳</span>
      <div>
        <h2>小物有用，日常有光。</h2>
        <p>愿每一件陪伴你的小物，都能留下一点喜欢的理由。</p>
      </div>
      <span class="story-end">LESS, BUT LOVELY.</span>
    </section>
  </div>

  <dialog ref="dialog" class="product-dialog" aria-labelledby="detail-title">
    <template v-if="selected"
      ><div class="dialog-top">
        <span class="kicker">EVERYDAY FINDS</span
        ><button
          class="close"
          aria-label="关闭商品详情"
          @click="dialog.close()"
        >
          ×
        </button>
      </div>
      <div class="product-detail-body">
        <div class="detail-gallery">
          <img
            class="dialog-image"
            :src="currentImage"
            :alt="selected.name + '商品图片'"
            @error="(event) => (event.target.src = '/images/book-fallback.svg')"
          />
          <div
            v-if="gallery.length > 1"
            class="gallery-thumbnails"
            aria-label="商品图片"
          >
            <button
              v-for="(image, index) in gallery"
              :key="image"
              :aria-label="'查看商品图片' + (index + 1)"
              :aria-pressed="currentImage === image"
              @click="currentImage = image"
            >
              <img
                :src="image"
                :alt="selected.name + '第' + (index + 1) + '张图片'"
              />
            </button>
          </div>
        </div>
        <div class="dialog-info">
          <span class="kicker">{{ selected.category }}</span>
          <h2 id="detail-title">{{ selected.name }}</h2>
          <p class="detail-price">¥{{ money(selected.price) }}</p>
          <p
            v-if="
              selected.originalName && selected.originalName !== selected.name
            "
            class="original-name"
          >
            {{ selected.originalName }}
          </p>
          <p>{{ selected.description }}</p>
          <dl v-if="specifications.length" class="product-specifications">
            <template v-for="(spec, index) in specifications" :key="index"
              ><dt>{{ spec.label }}</dt>
              <dd>{{ spec.value }}</dd></template
            >
          </dl>
          <p v-if="selected.sourcePrice" class="source-price">
            原站参考价：{{ selected.sourceCurrency }}
            {{ Number(selected.sourcePrice).toFixed(2) }} · 采集于
            {{ selected.sourceObservedAt?.slice(0, 10)
            }}<br />本站人民币金额为独立演示定价。
          </p>
          <div class="stock">
            {{
              selected.stock > 0
                ? "现有库存 " + selected.stock + " 件"
                : "暂时售罄"
            }}
          </div>
          <p v-if="selected.sourceType !== 'ORIGINAL'" class="source-note">
            {{
              selected.sourceType === "MERCHANT_CATALOG"
                ? "真实商品资料 · " + selected.merchantName
                : selected.sourceType === "OPEN_LIBRARY"
                  ? "真实书目资料 · Open Library"
                  : "电商原型目录 · DummyJSON"
            }}
            <a
              :href="selected.sourceUrl"
              target="_blank"
              rel="noopener noreferrer"
              >查看来源 ↗</a
            >
          </p>
          <p v-if="selected.sourceType === 'OPEN_LIBRARY'" class="image-note">
            封面为本站原创书目示意设计，非出版社实物封面。
          </p>
          <p class="stage-note">
            人民币价格和库存为课程演示数据，不代表实际销售承诺。
          </p>
        </div>
      </div>
      <div class="product-purchase-bar">
        <div>
          <strong>¥{{ money(selected.price) }}</strong
          ><span>库存 {{ selected.stock }} 件 · 课程演示购买</span>
        </div>
        <button
          class="primary"
          :disabled="selected.stock === 0"
          @click="addSelected"
        >
          {{ selected.stock > 0 ? "加入购物袋 +" : "暂时售罄" }}
        </button>
      </div></template
    >
  </dialog>
</template>
