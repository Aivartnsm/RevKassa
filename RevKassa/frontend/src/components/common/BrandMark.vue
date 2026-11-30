<template>
  <!-- Small monogram (sirkel) and name for the headers. The SVG is drawn as a mask, so it takes the text colour. -->
  <span class="brand-mark">
    <span class="brand-mark-sirkel" :style="{ maskImage: maskUrl, webkitMaskImage: maskUrl }" aria-hidden="true"></span>
    <span class="brand-mark-name">Revelia</span>
  </span>
</template>

<script>
import sirkelUrl from '@/assets/brand/sirkel.svg'

export default {
  name: 'BrandMark',
  data() {
    return {
      maskUrl: 'url("' + sirkelUrl + '")'
    }
  }
}
</script>

<style scoped>
.brand-mark {
  display: inline-flex;
  align-items: center;
  gap: 10px;
}

.brand-mark-sirkel {
  width: calc(var(--brand-mark-height, 28px) * 0.47);
  height: var(--brand-mark-height, 28px);
  background: currentColor;
  mask-repeat: no-repeat;
  mask-position: center;
  mask-size: contain;
  -webkit-mask-repeat: no-repeat;
  -webkit-mask-position: center;
  -webkit-mask-size: contain;
}

.brand-mark-name {
  font-family: var(--font-display);
  font-size: var(--brand-name-size, 24px);
  font-weight: 700;
  letter-spacing: 1.5px;
  text-transform: uppercase;
  line-height: 1;
}
</style>
