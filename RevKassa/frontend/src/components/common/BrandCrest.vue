<template>
  <div class="brand-crest" :class="'brand-crest--' + size">
    <div class="crest">
      <img :src="vappUrl" alt="Revelia vapp" class="crest-image">
    </div>
    <div class="crest-name">Revelia</div>
    <div class="crest-rule" aria-hidden="true"></div>
  </div>
</template>

<script>
import vappUrl from '@/assets/brand/vapp.png'

export default {
  name: 'BrandCrest',
  props: {
    size: {
      type: String,
      default: 'medium',
      validator: value => ['small', 'medium', 'large'].includes(value)
    }
  },
  data() {
    return {
      vappUrl: vappUrl
    }
  }
}
</script>

<style scoped>
.brand-crest {
  --crest-size: 150px;
  --name-size: 28px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 10px;
  text-align: center;
}

.brand-crest--small {
  --crest-size: 120px;
  --name-size: 26px;
}

.brand-crest--large {
  --crest-size: 290px;
  --name-size: 40px;
}

/* The coat of arms is always shown in its original colours. The soft light behind it only separates its
   black flags from the black page. */
.crest {
  width: calc(var(--crest-size) * 1.25);
  height: calc(var(--crest-size) * 1.12);
  display: flex;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background: radial-gradient(closest-side, rgba(244, 246, 245, 0.16), rgba(244, 246, 245, 0.06) 55%, rgba(244, 246, 245, 0) 100%);
}

.crest-image {
  width: var(--crest-size);
  height: var(--crest-size);
  object-fit: contain;
}

.crest-name {
  font-family: var(--font-display);
  font-size: var(--name-size);
  font-weight: 700;
  letter-spacing: 2px;
  text-transform: uppercase;
  line-height: 1;
}

.crest-rule {
  width: 44px;
  height: 2px;
  background: var(--color-gold);
}
</style>
