<!-- AI 辅助实现（Codex、ZCode）。新增与编辑商品的对话框，包含图片上传与预设图片。 -->
<script setup>
import { ref } from "vue";
import { request } from "../../lib/api";
import { notify } from "../../lib/shop";
import { useAction } from "../../lib/action";

const emit = defineEmits(["saved"]);
const dialog = ref(null),
  uploading = ref(false),
  editingId = ref(null);
const { busy, run } = useAction();
/** 新商品的默认资料。 */
const blank = () => ({
  name: "",
  category: "日常选物",
  price: 28,
  stock: 20,
  imageUrl: "/images/notebook.svg",
  tagline: "",
  description: "",
  active: true,
});
const form = ref(blank());
const PRESETS = ["notebook", "bag", "bookmark", "book-fallback"];

/** 打开对话框：product 为 null 时是新增，否则把商品资料复制到表单。 */
function open(product) {
  editingId.value = product?.id || null;
  form.value = product
    ? {
        name: product.name,
        category: product.category,
        price: product.price,
        stock: product.stock,
        imageUrl: product.imageUrl,
        tagline: product.tagline,
        description: product.description,
        active: !!product.active,
      }
    : blank();
  dialog.value.showModal();
}
async function uploadImage(event) {
  const file = event.target.files?.[0];
  if (!file) return;
  if (file.size > 4 * 1024 * 1024) {
    notify("图片不能超过4MB", "error");
    event.target.value = "";
    return;
  }
  uploading.value = true;
  try {
    const body = new FormData();
    body.append("file", file);
    const result = await request("/admin/images", { method: "POST", body });
    form.value.imageUrl = result.imageUrl;
    notify("图片已上传，可预览后保存商品。");
  } catch (e) {
    notify(e.message, "error");
  } finally {
    uploading.value = false;
    event.target.value = "";
  }
}
async function save() {
  const saved = await run(() =>
    request(
      "/admin/products" + (editingId.value ? "/" + editingId.value : ""),
      { method: editingId.value ? "PUT" : "POST", body: form.value },
    ),
  );
  if (!saved) return;
  dialog.value.close();
  notify("商品资料已保存。");
  emit("saved");
}
defineExpose({ open });
</script>
<template>
  <dialog ref="dialog" class="editor-dialog" aria-labelledby="edit-title">
    <div class="dialog-top">
      <h2 id="edit-title">{{ editingId ? "编辑商品" : "添加一件新选物" }}</h2>
      <button
        class="close"
        aria-label="关闭商品编辑"
        :disabled="busy || uploading"
        @click="dialog.close()"
      >
        ×
      </button>
    </div>
    <form class="editor-form" @submit.prevent="save">
      <label
        >商品名称<input v-model="form.name" required maxlength="100"
      /></label>
      <div class="form-columns">
        <label
          >分类<input v-model="form.category" required maxlength="40" /></label
        ><label
          >售价<input
            v-model.number="form.price"
            required
            type="number"
            min="0.01"
            max="999999.99"
            step="0.01" /></label
        ><label
          >可售库存<input
            v-model.number="form.stock"
            required
            type="number"
            min="0"
            max="1000000"
            step="1"
        /></label>
      </div>
      <label
        >商品图片地址<input
          v-model="form.imageUrl"
          required
          maxlength="255"
          placeholder="/images/notebook.svg"
      /></label>
      <div class="upload-panel">
        <img :src="form.imageUrl" alt="商品图片预览" /><label
          >{{ uploading ? "正在上传…" : "上传商品封面（JPEG / PNG，不超过4MB）"
          }}<input
            type="file"
            accept="image/jpeg,image/png"
            :disabled="uploading || busy"
            @change="uploadImage"
        /></label>
      </div>
      <div class="image-presets">
        <button
          v-for="name in PRESETS"
          :key="name"
          type="button"
          @click="form.imageUrl = '/images/' + name + '.svg'"
        >
          <img :src="'/images/' + name + '.svg'" :alt="name + '预设图片'" />
        </button>
      </div>
      <label>一句话介绍<input v-model="form.tagline" maxlength="100" /></label
      ><label
        >商品详情<textarea
          v-model="form.description"
          rows="4"
          maxlength="2000"
        ></textarea></label
      ><label class="checkbox-label"
        ><input v-model="form.active" type="checkbox" /> 在店铺展示此商品</label
      ><button class="primary wide" :disabled="busy || uploading">
        {{ busy ? "正在保存…" : "保存商品资料" }}
      </button>
    </form>
  </dialog>
</template>
