<template>
  <!-- One drink on the shelf: the whole column (product, shelf, name, price) is the button; a tap adds one -->
  <button type="button" class="shelf-product" :class="{ 'shelf-product--in-basket': quantity > 0 }"
          :aria-label="ariaLabel" @click="$emit('event-add', product)">
    <span class="shelf-stage">
      <span class="figure-wrap">
        <ProductFigure :product="product" :glow="quantity > 0" />
        <span v-if="quantity > 0" class="shelf-quantity" aria-hidden="true">{{ quantity }}</span>
      </span>
    </span>
    <span class="shelf-board" aria-hidden="true"></span>
    <span class="shelf-text">
      <span class="shelf-name">{{ product.name }}</span>
      <span class="shelf-price">{{ priceText }}</span>
      <span class="shelf-meta">{{ metaText }}</span>
    </span>
  </button>
</template>

<script>
import ProductFigure from '@/components/common/ProductFigure.vue'
import { formatEuro } from '@/utils/format'

// "Viimased": only a few left in the fridge
const FEW_LEFT = 6

export default {
  name: 'ShelfProduct',
  components: { ProductFigure },
  props: {
    product: {
      type: Object,
      required: true
    },
    quantity: {
      type: Number,
      default: 0
    }
  },
  emits: ['event-add'],
  computed: {
    priceText() {
      return formatEuro(this.product.priceCents)
    },
    isLastOnes() {
      return this.product.stockQty > 0 && this.product.stockQty <= FEW_LEFT
    },
    // "Viimased · Lager · 500 ml"
    metaText() {
      return [this.isLastOnes ? 'Viimased' : null, this.product.style,
        this.product.volumeMl ? this.product.volumeMl + ' ml' : null].filter(part => part).join(' · ')
    },
    ariaLabel() {
      const inBasket = this.quantity > 0 ? ', korvis ' + this.quantity : ''
      return 'Lisa ' + this.product.name + ', ' + this.priceText + inBasket
    }
  }
}
</script>

<style scoped>
.shelf-product {
  min-width: 0;
  padding: 0;
  margin: 0;
  display: flex;
  flex-direction: column;
  align-items: stretch;
  border: none;
  border-radius: 0;
  background: none;
  color: var(--color-text);
  font: inherit;
  text-align: center;
  touch-action: manipulation;
  cursor: pointer;
}

.shelf-product:focus-visible {
  outline: 3px solid var(--color-accent);
  outline-offset: -3px;
  border-radius: var(--radius-md);
}

/* As tall as a bottle, so bottles and cans all stand on the same shelf */
.shelf-stage {
  height: calc(248px * var(--shelf-scale, 1));
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.shelf-product--in-basket .shelf-stage {
  background: radial-gradient(ellipse 45% 30% at 50% 100%, rgba(76, 194, 122, 0.28) 0%, rgba(0, 0, 0, 0) 100%);
}

.figure-wrap {
  position: relative;
  display: inline-flex;
}

/* On the product's shoulder */
.shelf-quantity {
  position: absolute;
  top: -8px;
  right: -20px;
  min-width: 34px;
  height: 34px;
  padding: 0 8px;
  box-sizing: border-box;
  border-radius: 17px;
  border: 2px solid var(--color-bg);
  background: var(--color-primary);
  color: #FFFFFF;
  font-weight: 700;
  font-size: 17px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.shelf-product:active .figure-wrap {
  transform: translateY(2px);
}

.shelf-board {
  height: 12px;
  background: var(--color-surface-raised);
  border-top: 2px solid var(--color-line-strong);
}

.shelf-text {
  padding: 8px 4px 14px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.shelf-name {
  font-size: 15px;
  font-weight: 700;
  line-height: 1.2;
  overflow-wrap: anywhere;
}

.shelf-price {
  font-family: var(--font-display);
  font-size: 26px;
  font-weight: 700;
  line-height: 1.15;
  color: var(--color-accent);
}

.shelf-meta {
  font-size: 13px;
  color: var(--color-text-muted);
}

@media (min-width: 1024px) {
  .shelf-name {
    font-size: 16px;
  }

  .shelf-price {
    font-size: 28px;
  }
}
</style>
