// AI 辅助实现（ZCode）。经营概览的销售趋势图数据。
import { toDateInput } from "./format.js";

/**
 * 把统计接口返回的每日销售额补齐成从 from 到 to 的连续日期序列。
 *
 * 没有销售额的日期补 0；height 是换算后的柱高（百分比），最高的那一天为 100，
 * 有销售额的日期至少为 3，保证小额销售也能看到。
 */
export function dailySeries(data, from, to) {
  const days = [];
  const first = new Date(from + "T12:00:00"),
    last = new Date(to + "T12:00:00");
  // 最多显示 366 天；正午作为时间点，避免跨夏令时时出现重复或缺失的日期。
  for (
    let date = new Date(first);
    date <= last && days.length < 366;
    date.setDate(date.getDate() + 1)
  ) {
    const key = toDateInput(date);
    const row = data.find((r) => String(r.day).slice(0, 10) === key);
    days.push({ day: key.slice(5), value: Number(row?.revenue || 0) });
  }
  const max = Math.max(1, ...days.map((d) => d.value));
  return days.map((d) => ({
    ...d,
    height: Math.max(d.value ? 3 : 0, (d.value / max) * 100),
  }));
}
