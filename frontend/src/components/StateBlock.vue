<!-- AI 辅助实现（ZCode）。加载中与加载失败的提示；两者都没有时不显示任何内容。 -->
<script setup>
defineProps({
  loading: Boolean,
  text: { type: String, default: "正在加载…" },
  error: { type: String, default: "" },
});
defineEmits(["retry"]);
</script>
<template>
  <div v-if="loading" class="state">{{ text }}</div>
  <div v-else-if="error" class="state" role="alert">
    <p>{{ error }}</p>
    <button @click="$emit('retry')">重新加载</button>
  </div>
</template>
