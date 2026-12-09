<script setup>
import { ref } from 'vue'
import { Search } from '@element-plus/icons-vue'

defineProps({
  title: { type: String, required: true },
  fixedTitle: { type: Boolean, default: true },
  alignActionEnd: Boolean,
  searchLabel: String,
  searchPlaceholder: String,
})
const query = defineModel('query', { type: String })
defineEmits(['search'])
const searchBox = ref(null)

defineExpose({ focusSearch: () => searchBox.value?.focus() })
</script>

<template>
  <div class="collection-page">
    <div class="collection-content">
      <header class="collection-heading">
        <div class="collection-title-row">
          <div class="collection-title">
            <h1 :class="{ 'collection-fixed-title': fixedTitle }">{{ title }}</h1>
            <slot name="title-meta" />
          </div>
          <img class="collection-brand" src="/brand/paperlark-stacked.svg" alt="Paperlark 云笺" width="966" height="432" />
        </div>
        <div v-if="searchLabel || $slots.action" class="collection-toolbar" :class="{ 'collection-toolbar-end': alignActionEnd }">
          <form v-if="searchLabel" class="collection-search" role="search" @submit.prevent="$emit('search')">
            <input ref="searchBox" v-model="query" type="search" :placeholder="searchPlaceholder || searchLabel" :aria-label="searchLabel" />
            <button class="collection-search-submit" type="submit" aria-label="搜索"><Search aria-hidden="true" /></button>
          </form>
          <slot name="action" />
        </div>
      </header>
      <slot />
    </div>
  </div>
</template>

<style scoped>
@font-face {
  font-family: "Paperlark Page Titles";
  src: url("/fonts/noto-serif-sc-page-titles.woff2") format("woff2");
  font-style: normal;
  font-weight: 700;
  font-display: swap;
}

.collection-page {
  position: relative;
  isolation: isolate;
}
.collection-page::before {
  content: "";
  position: absolute;
  z-index: -1;
  inset: 0 0 auto auto;
  width: min(62%, 730px);
  height: 215px;
  pointer-events: none;
  background: repeating-radial-gradient(ellipse at 85% -35px, transparent 0 63px, #b0916c4a 64px 66px);
  mask-image: radial-gradient(ellipse at 85% 0%, #000 12%, #0009 51%, transparent 75%);
}
.collection-content { max-width: 1420px; margin: 0 auto; padding: 23px clamp(22px, 4.2vw, 62px) 50px; }
.collection-heading { --accent: #8b6848; --muted: #81776d; display: grid; gap: 14px; margin-bottom: 23px; }
.collection-title-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
.collection-title { display: flex; align-items: center; flex-wrap: wrap; gap: 6px 10px; min-width: 0; }
.collection-title h1 { margin: 0; font: 700 clamp(30px, 3.1vw, 42px)/1.25 var(--display); letter-spacing: .025em; overflow-wrap: anywhere; }
.collection-title .collection-fixed-title { font-family: "Paperlark Page Titles", var(--display); }
.collection-brand { display: block; flex: none; width: clamp(182px, 18vw, 246px); max-width: 46%; height: auto; transform: translate(-28%, 27%); }
.collection-toolbar { display: flex; align-items: center; gap: 12px; }
.collection-toolbar-end { justify-content: flex-end; }
.collection-search { display: flex; align-items: center; gap: 9px; width: min(100%, 370px); min-width: 0; padding: 0 4px 0 14px; height: 37px; border: 1px solid var(--line); border-radius: 999px; background: #fff; color: var(--muted); transition: border-color 160ms ease, box-shadow 160ms ease; }
.collection-search:hover { border-color: #d2c5b7; }
.collection-search:focus-within { border-color: var(--accent); box-shadow: 0 0 0 3px #8b684815; }
.collection-search input { flex: 1; width: 100%; min-width: 0; border: 0; background: transparent; color: var(--ink); padding: 6px 0; outline: none; font-size: 13px; }
.collection-search input::placeholder { color: var(--muted); }
.collection-search-submit { display: grid; place-items: center; flex: none; width: 28px; height: 28px; padding: 0; border: 0; border-radius: 50%; background: #f3e9da; color: #6f4e30; font-size: 15px; transition: background-color 160ms ease; }
.collection-search-submit:hover { background: #eadbc8; }
.collection-toolbar :slotted(.collection-action) { display: inline-flex; align-items: center; flex: none; white-space: nowrap; gap: 8px; border: 1px solid #805d3f; background: #805d3f; color: #fffaf3; border-radius: 999px; min-height: 39px; padding: 7px 16px; font-size: 13px; font-weight: 600; transition: background-color 160ms ease, border-color 160ms ease; }
.collection-toolbar :slotted(.collection-action:hover) { background: #704e32; border-color: #704e32; }
.collection-toolbar :slotted(.collection-action-secondary) { border-color: var(--line); background: var(--paper); color: var(--accent); }
.collection-toolbar :slotted(.collection-action-secondary:hover) { border-color: #c9aa8b; background: var(--accent-light); }

@media (min-width: 1061px) {
  .collection-toolbar-end { padding-top: 16px; }
}
@media (max-width: 1060px) {
  .collection-brand { transform: translate(-20px, 10px); }
}
@media (max-width: 760px) {
  .collection-page::before {
    width: 86%;
    height: 170px;
    opacity: .65;
    background: repeating-radial-gradient(ellipse at 85% -35px, transparent 0 32px, #b0916c4a 33px 34px);
  }
  .collection-content { padding-top: 20px; }
  .collection-toolbar { gap: 10px; }
  .collection-search { flex: 1; }
}
@media (max-width: 600px) {
  .collection-content { padding-inline: 12px; }
  .collection-heading { margin-bottom: 20px; }
  .collection-title h1 { font-size: clamp(24px, 7vw, 30px); }
  .collection-brand { width: 158px; transform: translate(-5px, 4px); }
  .collection-search { padding-left: 9px; }
  .collection-toolbar :slotted(.collection-action) { min-height: 34px; padding-inline: 10px; gap: 5px; font-size: 12px; }
}
</style>
