<!-- AI 辅助实现（Codex、ZCode）。经营概览：日期范围、统计指标、销售趋势、订单状态分布、畅销商品与 CSV 导出。 -->
<script setup>
import { ref, computed } from "vue";
import { request } from "../../lib/api";
import { toDateInput } from "../../lib/format";
import { validReportRange } from "../../lib/report-range";
import { notify, money, statuses } from "../../lib/shop";
import { dailySeries } from "../../lib/trend";
import { useAction } from "../../lib/action";
import StateBlock from "../StateBlock.vue";

const stats = ref(null),
  loading = ref(true),
  error = ref("");
const { run } = useAction();
// 默认查看最近 14 天（含今天）。
const end = new Date(),
  start = new Date();
start.setDate(start.getDate() - 13);
const fromDate = ref(toDateInput(start)),
  toDate = ref(toDateInput(end)),
  includeSamples = ref(true);
const reportQuery = () =>
  new URLSearchParams({
    from: fromDate.value,
    to: toDate.value,
    includeSamples: String(includeSamples.value),
  });
// 接口只返回有销售额的日期，这里补齐成连续的每一天。
const trend = computed(() =>
  dailySeries(
    stats.value?.trend || [],
    stats.value?.range?.from || fromDate.value,
    stats.value?.range?.to || toDate.value,
  ),
);
async function load() {
  if (!validReportRange(fromDate.value, toDate.value)) {
    notify("请选择前后顺序正确且不超过一年的日期范围", "error");
    return;
  }
  loading.value = true;
  error.value = "";
  try {
    stats.value = await request("/admin/stats?" + reportQuery());
  } catch (e) {
    error.value = e.message;
  } finally {
    loading.value = false;
  }
}
function exportReport() {
  if (!validReportRange(fromDate.value, toDate.value)) {
    notify("请先修正报表日期范围", "error");
    return;
  }
  run(async () => {
    const blob = await request("/admin/reports/sales.csv?" + reportQuery(), {
      responseType: "blob",
    });
    const url = URL.createObjectURL(blob),
      anchor = document.createElement("a");
    anchor.href = url;
    anchor.download =
      "拾光销售报表-" + fromDate.value + "-" + toDate.value + ".csv";
    anchor.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  });
}
// 切换到本标签页与点击“刷新数据”时重新读取统计。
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
    <section v-if="!loading && !error && stats" class="dashboard">
      <form class="report-controls" @submit.prevent="load">
        <label>开始日期<input v-model="fromDate" type="date" required /></label
        ><label>结束日期<input v-model="toDate" type="date" required /></label
        ><label class="checkbox-label"
          ><input
            v-model="includeSamples"
            type="checkbox"
          />包含预置演示订单</label
        ><button class="primary">更新统计</button
        ><button type="button" class="secondary" @click="exportReport">
          导出 CSV
        </button>
      </form>
      <p class="muted">
        订单数量按创建日期筛选，销售额按付款日期筛选。当前{{
          stats.range.includeSamples ? "包含" : "不包含"
        }}预置演示订单。
      </p>
      <div class="metric-grid">
        <article>
          <span>已付款销售额</span
          ><strong>¥{{ money(stats.summary.revenue) }}</strong
          ><small>待发货、已发货及已完成订单</small>
        </article>
        <article>
          <span>全部订单</span><strong>{{ stats.summary.totalOrders }}</strong
          ><small>含待付款与已取消</small>
        </article>
        <article>
          <span>待发货订单</span
          ><strong>{{ stats.summary.pendingShipment }}</strong
          ><small>及时回应每一份喜欢</small>
        </article>
        <article>
          <span>在售商品 / 顾客</span
          ><strong
            >{{ stats.activeProducts }} <em>/ {{ stats.customers }}</em></strong
          ><small>当前商品目录与顾客数</small>
        </article>
      </div>
      <div class="dashboard-columns">
        <article class="chart-panel">
          <div class="panel-title">
            <h2>所选日期销售趋势</h2>
            <span>按付款日期统计</span>
          </div>
          <div
            class="bar-chart"
            role="img"
            :aria-label="
              stats.range.from + '至' + stats.range.to + '每天销售额柱状图'
            "
          >
            <div
              v-for="point in trend"
              :key="point.day"
              class="bar-column"
              :title="point.day + ' 销售额 ¥' + money(point.value)"
            >
              <div class="bar-track">
                <div class="bar" :style="{ height: point.height + '%' }">
                  <span v-if="point.value">{{ money(point.value) }}</span>
                </div>
              </div>
              <small>{{ point.day }}</small>
            </div>
          </div>
          <p v-if="!stats.trend.length" class="chart-empty">
            还没有已付款订单，完成一笔演示购买后即可看到趋势。
          </p>
          <div
            v-if="stats.statusDistribution.length"
            class="state-distribution"
          >
            <h3>订单流转</h3>
            <div
              class="segmented-status"
              role="img"
              aria-label="当前订单状态数量分布"
            >
              <span
                v-for="item in stats.statusDistribution"
                :key="item.status"
                :class="item.status"
                :title="statuses[item.status] + ' ' + item.count + '笔'"
                :style="{
                  width:
                    (Number(item.count) /
                      Math.max(1, Number(stats.summary.totalOrders))) *
                      100 +
                    '%',
                }"
              ></span>
            </div>
            <div class="distribution-legend">
              <span v-for="item in stats.statusDistribution" :key="item.status"
                ><i :class="item.status"></i>{{ statuses[item.status] }}
                <strong>{{ item.count }}</strong></span
              >
            </div>
          </div>
        </article>
        <article class="chart-panel">
          <div class="panel-title">
            <h2>畅销选物</h2>
            <span>按销售额排序</span>
          </div>
          <div v-if="!stats.topProducts.length" class="mini-empty">
            第一件畅销小物，等你发现。
          </div>
          <div
            v-for="(item, index) in stats.topProducts"
            :key="item.productId"
            class="top-product"
          >
            <span class="rank">{{ String(index + 1).padStart(2, "0") }}</span>
            <div>
              <strong>{{ item.productName }}</strong><small
                >{{ item.units }} 件</small
              >
            </div>
            <span>¥{{ money(item.revenue) }}</span>
          </div>
        </article>
      </div>
      <div class="dashboard-note">
        {{
          stats.range.includeSamples
            ? "统计包含预置演示订单与本次体验订单"
            : "已排除预置演示订单，仅统计本次体验订单"
        }}；价格与付款均为课程演示，不代表真实经营收入。
      </div>
    </section>
  </div>
</template>
