// AI 辅助实现（Codex、ZCode）。全局共享的界面状态（登录用户、购物袋数量、提示条）与通用工具。
import { reactive } from "vue";
import { request, session, setAuthenticationRequired } from "./api";
import { routeFromHash } from "./route.js";
export const shop = reactive({
  user: null,
  ready: false,
  authOpen: false,
  cartQuantity: 0,
  toast: "",
  toastKind: "success",
  route: routeFromHash(window.location.hash),
  pendingProduct: null,
  previousUserId: null,
  checkoutDraft: null,
  catalogState: {
    keyword: "",
    category: "",
    sort: "featured",
    page: 1,
    scrollY: 0,
  },
});
setAuthenticationRequired(() => {
  if (shop.user) shop.previousUserId = shop.user.id;
  shop.user = null;
  shop.cartQuantity = 0;
  shop.authOpen = true;
  notify("登录已过期，请重新登录后继续，购物袋仍会为你保留。", "error");
});
let toastTimeout;
export function notify(text, kind = "success") {
  clearTimeout(toastTimeout);
  shop.toast = text;
  shop.toastKind = kind;
  toastTimeout = setTimeout(() => {
    shop.toast = "";
  }, 4500);
}
export async function initialize() {
  try {
    shop.user = await session();
    if (shop.user) await refreshCart();
  } catch {
    /* Catalog can still be viewed; mutations show actionable errors. */
  } finally {
    shop.ready = true;
  }
}
export async function refreshCart() {
  if (!shop.user) {
    shop.cartQuantity = 0;
    return;
  }
  const cart = await request("/cart");
  shop.cartQuantity = cart.quantity;
  return cart;
}
export async function addToCart(productId, quantity = 1) {
  if (!shop.user) {
    shop.pendingProduct = { productId, quantity };
    shop.authOpen = true;
    return false;
  }
  try {
    const cart = await request("/cart", {
      method: "POST",
      body: { productId, quantity },
    });
    shop.cartQuantity = cart.quantity;
    notify("已加入购物袋，可通过页面下方“查看购物袋并结算”继续下单。");
    return true;
  } catch (e) {
    if (e.status === 401) {
      shop.pendingProduct = { productId, quantity };
      shop.user = null;
      shop.authOpen = true;
    }
    notify(e.message, "error");
    return false;
  }
}
export function navigate(path) {
  window.location.hash = path;
  shop.route = path;
  window.scrollTo({ top: 0, behavior: "smooth" });
}
export const money = (value) =>
  Number(value || 0).toLocaleString("zh-CN", {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
export const statuses = {
  PENDING_PAYMENT: "待付款",
  PAID: "待发货",
  SHIPPED: "已发货",
  COMPLETED: "已完成",
  CANCELLED: "已取消",
};
/** 付款方式的中文说明。DEMO 为顾客在本店完成的演示付款，FIXTURE 为预置演示订单。 */
export const paymentMethods = { DEMO: "演示付款", FIXTURE: "预置数据" };
export { formatTime as time } from "./format.js";
