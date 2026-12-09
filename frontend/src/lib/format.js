// AI 辅助实现（Codex、ZCode）。
// 接口统一返回不含时区的时间（服务器本地时间），例如 "2026-11-06T18:37:00"。
// 这里只负责把它显示成 "2026-11-06 18:37"，不做任何时区换算。
export function formatTime(value) {
  if (!value) return "—";
  return String(value).replace("T", " ").slice(0, 16);
}
