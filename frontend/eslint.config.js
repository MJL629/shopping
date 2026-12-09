// AI 辅助配置（ZCode）。ESLint 只负责代码质量，排版交给 Prettier。
import js from "@eslint/js";
import globals from "globals";
import vue from "eslint-plugin-vue";
import prettier from "eslint-config-prettier";

export default [
  { ignores: ["dist/", "node_modules/"] },
  js.configs.recommended,
  ...vue.configs["flat/recommended"],
  // 关闭所有与 Prettier 冲突的排版类规则。
  prettier,
  {
    languageOptions: {
      ecmaVersion: "latest",
      sourceType: "module",
      globals: globals.browser,
    },
    rules: {
      // App.vue 是根组件，按惯例不强制多单词命名。
      "vue/multi-word-component-names": ["error", { ignores: ["App"] }],
    },
  },
  {
    // 自动测试运行在 Node 上，可以使用 node:test 等全局对象。
    files: ["test/**/*.js"],
    languageOptions: {
      globals: { ...globals.browser, ...globals.node },
    },
  },
];
