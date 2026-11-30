<template>
  <!-- Phone: an action bar fixed just above the tab bar, with a spacer so the page can scroll past it.
       Tablet: shown in place, at the end of the page. -->
  <div class="bottom-bar-spacer" aria-hidden="true"></div>
  <div class="bottom-bar">
    <slot></slot>
  </div>
</template>

<script>
export default {
  name: 'BottomBar'
}
</script>

<style scoped>
.bottom-bar-spacer {
  height: 80px;
}

.bottom-bar {
  position: fixed;
  left: 0;
  right: 0;
  bottom: calc(var(--tabbar-height) + env(safe-area-inset-bottom));
  z-index: 9;
  padding: 10px 16px;
  border-top: 1px solid var(--color-line);
  background: var(--color-surface);
}

@media (min-width: 1024px) {
  .bottom-bar-spacer {
    display: none;
  }

  .bottom-bar {
    position: static;
    padding: 0;
    border-top: 0;
    background: transparent;
  }
}
</style>
