// AI 辅助实现（ZCode）。分页页数的计算。
/** 根据记录总数与每页条数计算页数，至少为 1 页。 */
export const pageCount = (total, size) => Math.max(1, Math.ceil(total / size));
