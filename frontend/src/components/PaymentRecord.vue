<!-- AI 辅助实现（ZCode）。订单的付款记录；未付款的订单没有 payment，此时不显示任何内容。 -->
<script setup>
import { money, paymentMethods } from "../lib/shop";
defineProps({ payment: { type: Object, default: null } });
</script>
<template>
  <p v-if="payment">
    <span class="muted">付款记录</span
    >{{ paymentMethods[payment.method] || payment.method }} · 流水号
    {{ payment.referenceNumber }} · ¥{{ money(payment.amount) }}
  </p>
</template>
