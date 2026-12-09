// AI 辅助实现（Codex、ZCode）。日期与时间的显示格式。
// 接口统一返回不含时区的时间（服务器本地时间），例如 "2026-11-06T18:37:00"。
// 这里只负责把它显示成 "2026-11-06 18:37"，不做任何时区换算。
export function formatTime(value) {
  if (!value) return "—";
  return String(value).replace("T", " ").slice(0, 16);
}

/** 把日期转成 <input type="date"> 使用的 yyyy-MM-dd 格式（按浏览器本地时间）。 */
export function toDateInput(value) {
  const date = new Date(value);
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}-${String(
    date.getDate(),
  ).padStart(2, "0")}`;
}
