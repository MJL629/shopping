// AI 辅助回归测试（Codex、ZCode）。订单与邮件的时间都由后端按同一种格式返回。
import { test } from "node:test";
import assert from "node:assert/strict";
import { formatTime } from "../src/lib/format.js";
test("timestamps are shown as server wall-clock time down to the minute", () => {
  assert.equal(formatTime("2026-11-06T17:35:00"), "2026-11-06 17:35");
  // 小数秒不应出现在页面上。
  assert.equal(formatTime("2026-11-06T16:10:00.123456"), "2026-11-06 16:10");
});
test("a missing timestamp shows a dash", () => {
  assert.equal(formatTime(null), "—");
  assert.equal(formatTime(""), "—");
});
