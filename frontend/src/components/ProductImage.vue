<!-- AI 辅助实现（ZCode）。商品图片：地址失效时自动换成站内的占位图。 -->
<script setup>
defineProps({
  src: { type: String, default: "" },
  alt: { type: String, default: "" },
  // 不传 loading 时浏览器按默认方式（立即）加载图片。
  loading: { type: String, default: null },
});
const FALLBACK = "/images/book-fallback.svg";
function fallback(event) {
  const image = event.target;
  // 占位图本身加载失败时不再重复设置，避免事件反复触发。
  if (image.src.endsWith(FALLBACK)) return;
  image.src = FALLBACK;
}
</script>
<template>
  <img :src="src" :alt="alt" :loading="loading" @error="fallback" />
</template>
