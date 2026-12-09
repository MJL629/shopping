// AI 辅助实现（ZCode）。把“一次可能失败的操作”统一包起来：执行期间按钮禁用，失败时用提示条说明原因。
import { ref } from "vue";
import { notify } from "./shop";

/**
 * 返回 busy（是否正在执行）与 run。
 *
 * run(action) 在已有操作进行时直接返回 false；否则执行 action，成功返回 true，失败时把原因显示为错误提示。
 */
export function useAction() {
  const busy = ref(false);
  async function run(action) {
    if (busy.value) return false;
    busy.value = true;
    try {
      await action();
      return true;
    } catch (e) {
      notify(e.message, "error");
      return false;
    } finally {
      busy.value = false;
    }
  }
  return { busy, run };
}
