// AI 辅助测试（ZCode）。经营概览的销售趋势：日期补齐与柱高换算。
import { test } from "node:test";
import assert from "node:assert/strict";
import { dailySeries } from "../src/lib/trend.js";
import { toDateInput } from "../src/lib/format.js";
import { pageCount } from "../src/lib/pagination.js";

test("missing days are filled with zero and the busiest day becomes the tallest bar", () => {
  const series = dailySeries(
    [
      { day: "2026-11-06", revenue: "100.00" },
      { day: "2026-11-08", revenue: "50.00" },
    ],
    "2026-11-05",
    "2026-11-08",
  );
  assert.deepEqual(
    series.map((point) => [point.day, point.value]),
    [
      ["11-05", 0],
      ["11-06", 100],
      ["11-07", 0],
      ["11-08", 50],
    ],
  );
  // 最高的一天为 100%；其余按比例换算；没有销售额的日期柱高为 0。
  assert.deepEqual(
    series.map((point) => Math.round(point.height)),
    [0, 100, 0, 50],
  );
});

test("small sales still get a visible bar and an empty range does not break the chart", () => {
  const series = dailySeries(
    [
      { day: "2026-11-06", revenue: "1000.00" },
      { day: "2026-11-07", revenue: "1.00" },
    ],
    "2026-11-06",
    "2026-11-07",
  );
  // 1 元相对 1000 元不足 1%，仍然保留 3% 的最小柱高。
  assert.equal(series[1].height, 3);
  assert.deepEqual(dailySeries([], "2026-11-06", "2026-11-05"), []);
});

test("page count is at least one and rounds up to whole pages", () => {
  assert.equal(pageCount(0, 8), 1);
  assert.equal(pageCount(8, 8), 1);
  assert.equal(pageCount(9, 8), 2);
  // 页数刚好整除时不会多出一页。
  assert.equal(pageCount(81, 9), 9);
});

test("dates are formatted for date inputs using local time", () => {
  assert.equal(toDateInput(new Date(2026, 10, 9)), "2026-11-09");
  assert.equal(toDateInput(new Date(2026, 0, 3)), "2026-01-03");
});
