<!-- AI 辅助实现（Codex、ZCode）。商品详情对话框：图片、规格、价格与来源说明，并可加入购物袋。 -->
<script setup>
import { ref, computed, nextTick } from "vue";

const props = defineProps({
  // 父组件读取到的商品资料；为 null 时对话框没有内容。
  product: { type: Object, default: null },
});
const emit = defineEmits(["add"]);
const dialog = ref(null);
const currentImage = ref("");
// 商品页的价格不显示千位分隔符，例如 1234.50。
const money = (value) => Number(value).toFixed(2);

/** 把接口返回的 JSON 数组字符串解析成数组；内容不是数组时按空数组处理。 */
function parseList(value) {
  try {
    const parsed = JSON.parse(value || "[]");
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}
// 主图与详情图合并后去重，第一张作为默认显示的图片。
const gallery = computed(() =>
  props.product
    ? [
        ...new Set([
          props.product.imageUrl,
          ...parseList(props.product.galleryJson),
        ]),
      ]
    : [],
);
const specifications = computed(() =>
  parseList(props.product?.specificationsJson),
);
/** 显示父组件刚读取到的商品。等界面更新后再打开，对话框里才有内容。 */
async function open() {
  await nextTick();
  currentImage.value = props.product.imageUrl;
  if (!dialog.value.open) dialog.value.showModal();
}
defineExpose({ open, close: () => dialog.value.close() });
</script>
<template>
  <dialog ref="dialog" class="product-dialog" aria-labelledby="detail-title">
    <template v-if="product"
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
            :alt="product.name + '商品图片'"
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
                :alt="product.name + '第' + (index + 1) + '张图片'"
              />
            </button>
          </div>
        </div>
        <div class="dialog-info">
          <span class="kicker">{{ product.category }}</span>
          <h2 id="detail-title">{{ product.name }}</h2>
          <p class="detail-price">¥{{ money(product.price) }}</p>
          <p
            v-if="product.originalName && product.originalName !== product.name"
            class="original-name"
          >
            {{ product.originalName }}
          </p>
          <p>{{ product.description }}</p>
          <dl v-if="specifications.length" class="product-specifications">
            <template v-for="(spec, index) in specifications" :key="index"
              ><dt>{{ spec.label }}</dt>
              <dd>{{ spec.value }}</dd></template
            >
          </dl>
          <p v-if="product.sourcePrice" class="source-price">
            原站参考价：{{ product.sourceCurrency }}
            {{ Number(product.sourcePrice).toFixed(2) }} · 采集于
            {{ product.sourceObservedAt?.slice(0, 10)
            }}<br />本站人民币金额为独立演示定价。
          </p>
          <div class="stock">
            {{
              product.stock > 0
                ? "现有库存 " + product.stock + " 件"
                : "暂时售罄"
            }}
          </div>
          <p v-if="product.sourceType !== 'ORIGINAL'" class="source-note">
            {{
              product.sourceType === "MERCHANT_CATALOG"
                ? "真实商品资料 · " + product.merchantName
                : product.sourceType === "OPEN_LIBRARY"
                  ? "真实书目资料 · Open Library"
                  : "电商原型目录 · DummyJSON"
            }}
            <a
              :href="product.sourceUrl"
              target="_blank"
              rel="noopener noreferrer"
              >查看来源 ↗</a
            >
          </p>
          <p v-if="product.sourceType === 'OPEN_LIBRARY'" class="image-note">
            封面为本站原创书目示意设计，非出版社实物封面。
          </p>
          <p class="stage-note">
            人民币价格和库存为课程演示数据，不代表实际销售承诺。
          </p>
        </div>
      </div>
      <div class="product-purchase-bar">
        <div>
          <strong>¥{{ money(product.price) }}</strong
          ><span>库存 {{ product.stock }} 件 · 课程演示购买</span>
        </div>
        <button
          class="primary"
          :disabled="product.stock === 0"
          @click="emit('add')"
        >
          {{ product.stock > 0 ? "加入购物袋 +" : "暂时售罄" }}
        </button>
      </div></template
    >
  </dialog>
</template>
