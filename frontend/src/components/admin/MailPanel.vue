<!-- AI 辅助实现（Codex、ZCode）。发货邮件：查看发送记录与内容，重试发送失败的邮件。 -->
<script setup>
import { ref } from "vue";
import { request } from "../../lib/api";
import { notify, time } from "../../lib/shop";
import { useAction } from "../../lib/action";
import StateBlock from "../StateBlock.vue";
import MailDialog from "./MailDialog.vue";

const STATUS = {
  CAPTURED: "本地邮箱已收取",
  SENT: "SMTP已发送",
  PENDING: "待发送",
  SENDING: "发送中",
  FAILED: "发送失败",
};
const mails = ref([]),
  loading = ref(true),
  error = ref("");
const { run } = useAction();
const mailDialog = ref(null);

async function load() {
  loading.value = true;
  error.value = "";
  try {
    mails.value = await request("/admin/mail");
  } catch (e) {
    error.value = e.message;
  } finally {
    loading.value = false;
  }
}
async function retry(mail) {
  const queued = await run(() =>
    request("/admin/mail/" + mail.id + "/retry", { method: "POST" }),
  );
  if (!queued) return;
  notify("邮件已重新排队。");
  await load();
}
defineExpose({ reload: load, refresh: load });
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
        <p class="muted">
          本地测试邮箱只截取邮件，不会发送至真实外部收件人。正式 SMTP
          送达会显示“已发送”。
        </p>
      </div>
      <div class="table-wrap">
        <table>
          <thead>
            <tr>
              <th>邮件与订单</th>
              <th>收件人</th>
              <th>发送状态</th>
              <th>时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="mail in mails" :key="mail.id">
              <td>
                <strong>{{ mail.subject }}</strong><small class="block muted">{{
                  mail.orderNumber
                }}</small>
              </td>
              <td>{{ mail.recipient }}</td>
              <td>
                <span class="status-badge" :class="mail.status">{{
                  STATUS[mail.status]
                }}</span><small v-if="mail.lastError" class="block danger">{{
                  mail.lastError
                }}</small>
              </td>
              <td>{{ time(mail.sentAt || mail.createdAt) }}</td>
              <td>
                <div class="button-row">
                  <button class="text-button" @click="mailDialog.open(mail)">
                    查看</button
                  ><button
                    v-if="mail.status === 'FAILED'"
                    class="text-button"
                    @click="retry(mail)"
                  >
                    重试
                  </button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
        <p v-if="!mails.length" class="mini-empty">
          发出第一笔订单后，这里会出现确认邮件。
        </p>
      </div>
    </section>
    <MailDialog ref="mailDialog" />
  </div>
</template>
