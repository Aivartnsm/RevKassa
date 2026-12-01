<template>
  <!-- The product as it stands on the shelf: its cut-out picture, or a drawn bottle or can with the name on the label.
       Size: the parent sets --shelf-scale (1 = tablet: bottle 240 px, can 176 px tall) -->
  <span class="product-figure" :class="['product-figure--' + shapeClass, { 'product-figure--glow': glow, 'product-figure--tall': isTallCan }]">
    <img v-if="imageUrl" :src="imageUrl" alt="" draggable="false" class="figure-photo" @error="imageFailed = true">
    <template v-else>
      <!-- A tall can is the same drawing stretched upwards -->
      <svg v-if="isCan" class="figure-drawing" viewBox="0 0 96 176" preserveAspectRatio="none" aria-hidden="true">
        <rect x="14" y="0" width="68" height="12" rx="4" fill="#B9C1BD"></rect>
        <rect x="6" y="6" width="84" height="168" rx="12" :fill="labelColor"></rect>
        <rect x="6" y="18" width="84" height="4" fill="#0B0D0C" opacity="0.18"></rect>
        <rect x="6" y="158" width="84" height="4" fill="#0B0D0C" opacity="0.18"></rect>
        <rect x="13" y="28" width="5" height="124" rx="2.5" fill="#FFFFFF" opacity="0.2"></rect>
      </svg>
      <svg v-else class="figure-drawing" viewBox="0 0 100 240" aria-hidden="true">
        <rect x="38" y="0" width="24" height="13" rx="3" :fill="labelColor"></rect>
        <path :d="bottlePath" :fill="glassColor"></path>
        <rect x="12" y="126" width="76" height="74" :fill="labelColor"></rect>
        <rect x="12" y="82" width="76" height="14" :fill="labelColor" opacity="0.85"></rect>
        <rect x="19" y="104" width="5" height="122" rx="2.5" fill="#FFFFFF" opacity="0.18"></rect>
      </svg>
      <span class="figure-name" :style="{ color: textColor }" aria-hidden="true">{{ product.name }}</span>
    </template>
  </span>
</template>

<script>
import { DEFAULT_LABEL_COLOR, labelTextColor, productImageUrl, SHAPE_CAN } from '@/utils/products'

const TALL_CAN_FROM_ML = 500
// Brown glass, like most beer bottles
const GLASS_COLOR = '#5A3B17'
const BOTTLE_PATH = 'M40 12 H60 V60 C60 76 88 82 88 104 V228 C88 235 83 240 76 240 H24 C17 240 12 235 12 228 V104 C12 82 40 76 40 60 Z'

export default {
  name: 'ProductFigure',
  props: {
    // { id, name, shape, labelColor, imageVersion }
    product: {
      type: Object,
      required: true
    },
    // Glows green along its own outline (in the basket)
    glow: {
      type: Boolean,
      default: false
    },
    // Show the drawing even when there is a picture (the product form's preview of the drawing)
    drawingOnly: {
      type: Boolean,
      default: false
    }
  },
  data() {
    return {
      // A picture that does not load (e.g. removed meanwhile) is drawn instead
      imageFailed: false,
      glassColor: GLASS_COLOR,
      bottlePath: BOTTLE_PATH
    }
  },
  computed: {
    imageUrl() {
      return this.drawingOnly || this.imageFailed ? null : productImageUrl(this.product)
    },
    isCan() {
      return this.product.shape === SHAPE_CAN
    },
    // A 0.5 l can stands taller than a 0.33 l one (still shorter than a bottle)
    isTallCan() {
      return this.isCan && this.product.volumeMl >= TALL_CAN_FROM_ML
    },
    shapeClass() {
      return this.isCan ? 'can' : 'bottle'
    },
    labelColor() {
      return this.product.labelColor || DEFAULT_LABEL_COLOR
    },
    textColor() {
      return labelTextColor(this.product.labelColor)
    }
  },
  watch: {
    'product.imageVersion'() {
      this.imageFailed = false
    }
  }
}
</script>

<style scoped>
.product-figure {
  --figure-height: calc(240px * var(--shelf-scale, 1));
  --figure-width: calc(100px * var(--shelf-scale, 1));
  position: relative;
  display: inline-flex;
  align-items: flex-end;
  justify-content: center;
  height: var(--figure-height);
  filter: drop-shadow(0 12px 14px rgba(0, 0, 0, 0.6));
  pointer-events: none;
}

.product-figure--can {
  --figure-height: calc(176px * var(--shelf-scale, 1));
  --figure-width: calc(96px * var(--shelf-scale, 1));
}

.product-figure--can.product-figure--tall {
  --figure-height: calc(212px * var(--shelf-scale, 1));
  --figure-width: calc(96px * var(--shelf-scale, 1));
}

/* drop-shadow follows the picture's own outline, so the bottle itself glows, not a box around it */
.product-figure--glow {
  filter: drop-shadow(0 0 1px var(--color-accent)) drop-shadow(0 0 1px var(--color-accent))
    drop-shadow(0 0 10px rgba(76, 194, 122, 0.8));
}

.figure-photo {
  display: block;
  height: 100%;
  width: auto;
  max-width: calc(var(--figure-width) * 1.6);
  object-fit: contain;
}

.figure-drawing {
  display: block;
  height: 100%;
  width: var(--figure-width);
}

/* On the label: the bottle's label band, the can's middle */
.figure-name {
  position: absolute;
  left: 12%;
  right: 12%;
  top: 52.5%;
  height: 30.5%;
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
  text-align: center;
  font-size: calc(14px * var(--shelf-scale, 1));
  font-weight: 700;
  line-height: 1.1;
  overflow-wrap: anywhere;
}

.product-figure--can .figure-name {
  left: 10%;
  right: 10%;
  top: 27%;
  height: 48%;
  font-size: calc(16px * var(--shelf-scale, 1));
}
</style>
