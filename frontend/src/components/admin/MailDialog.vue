<!-- AI 辅助实现（Codex、ZCode）。查看一封发货确认邮件的内容。 -->
<script setup>
import { ref } from "vue";

const dialog = ref(null),
  selectedMail = ref(null);
function open(mail) {
  selectedMail.value = mail;
  dialog.value.showModal();
}
defineExpose({ open });
</script>
<template>
  <dialog ref="dialog" class="mail-dialog" aria-labelledby="mail-title">
    <div class="dialog-top">
      <h2 id="mail-title">发货确认邮件</h2>
      <button class="close" aria-label="关闭邮件" @click="dialog.close()">
        ×
      </button>
    </div>
    <div v-if="selectedMail" class="mail-content">
      <p><span class="muted">收件人</span> {{ selectedMail.recipient }}</p>
      <p>
        <strong>{{ selectedMail.subject }}</strong>
      </p>
      <pre>{{ selectedMail.body }}</pre>
      <p class="demo-notice">
        {{
          selectedMail.status === "CAPTURED"
            ? "该邮件已通过SMTP到达本地测试邮箱，未投递至外部邮箱。"
            : "发送状态以管理列表为准。"
        }}
      </p>
    </div>
  </dialog>
</template>
