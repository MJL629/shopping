<!-- AI 辅助实现（ZCode）。统一的分页控件：只负责显示和发出翻页事件，数据由父组件加载。 -->
<script setup>
defineProps({
  page: { type: Number, required: true },
  pages: { type: Number, required: true },
});
defineEmits(["change"]);
</script>
<template>
  <div class="pagination">
    <button :disabled="page <= 1" @click="$emit('change', page - 1)">
      上一页</button
    ><span>{{ page }} / {{ pages }}</span
    ><button :disabled="page >= pages" @click="$emit('change', page + 1)">
      下一页
    </button>
  </div>
</template>
