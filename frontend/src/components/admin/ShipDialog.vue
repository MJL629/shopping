<!-- AI 辅助实现（Codex、ZCode）。发货确认对话框：填写物流单号后把订单标记为已发货。 -->
<script setup>
import { ref } from "vue";
import { request } from "../../lib/api";
import { notify } from "../../lib/shop";
import { useAction } from "../../lib/action";

const emit = defineEmits(["shipped"]);
const dialog = ref(null);
const { busy, run } = useAction();
const shipping = ref({ id: null, trackingNumber: "" });

/** 打开对话框，并把物流单号预填为便于辨认的演示单号。 */
function open(order) {
  shipping.value = {
    id: order.id,
    trackingNumber: "DEMO-" + order.orderNumber,
  };
  dialog.value.showModal();
}
async function ship() {
  const shipped = await run(() =>
    request("/admin/orders/" + shipping.value.id + "/ship", {
      method: "POST",
      body: { trackingNumber: shipping.value.trackingNumber },
    }),
  );
  if (!shipped) return;
  dialog.value.close();
  notify("已标记发货，确认邮件已进入发送队列。");
  emit("shipped");
}
defineExpose({ open });
</script>
<template>
  <dialog ref="dialog" class="confirm-dialog" aria-labelledby="ship-title">
    <h2 id="ship-title">发货与通知</h2>
    <p class="muted">确认后订单进入已发货状态，并创建一封发货确认邮件。</p>
    <form @submit.prevent="ship">
      <label
        >演示物流单号<input
          v-model="shipping.trackingNumber"
          required
          maxlength="100"
      /></label>
      <div class="button-row">
        <button
          type="button"
          class="secondary"
          :disabled="busy"
          @click="dialog.close()"
        >
          返回</button
        ><button class="primary" :disabled="busy">
          {{ busy ? "正在处理…" : "确认发货并通知" }}
        </button>
      </div>
    </form>
  </dialog>
</template>
