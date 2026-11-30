<template>
  <!-- One drink in the buy view: a tap adds one to the basket -->
  <button type="button" class="product-tile" :class="{ 'product-tile--in-basket': quantity > 0 }"
          :aria-label="ariaLabel" @click="$emit('event-add', product)">
    <span class="tile-top">
      <span class="tile-name">{{ product.name }}</span>
      <span v-if="quantity > 0" class="tile-quantity" aria-hidden="true">{{ quantity }}</span>
    </span>
    <span class="tile-meta">{{ metaText }}</span>
    <span class="tile-spacer"></span>
    <span class="tile-bottom">
      <span class="tile-price">{{ priceText }}</span>
      <span v-if="isLastOnes" class="tile-note">Viimased</span>
    </span>
  </button>
</template>

<script>
import { formatEuro } from '@/utils/format'

// "Viimased": only a few left in the fridge
const FEW_LEFT = 6

export default {
  name: 'ProductTile',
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
    metaText() {
      return [this.product.style, this.product.volumeMl ? this.product.volumeMl + ' ml' : null].filter(part => part).join(' · ')
    },
    priceText() {
      return formatEuro(this.product.priceCents)
    },
    isLastOnes() {
      return this.product.stockQty > 0 && this.product.stockQty <= FEW_LEFT
    },
    ariaLabel() {
      const inBasket = this.quantity > 0 ? ', korvis ' + this.quantity : ''
      return 'Lisa ' + this.product.name + ', ' + this.priceText + inBasket
    }
  }
}
</script>

<style scoped>
.product-tile {
  min-height: 132px;
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 4px;
  text-align: left;
  border-radius: 14px;
  border: 2px solid var(--color-line);
  background: var(--color-surface);
  color: var(--color-text);
  touch-action: manipulation;
}

.product-tile:active {
  background: var(--color-surface-raised);
}

.product-tile--in-basket {
  border-color: var(--color-accent);
  background: #1A2E22;
}

.tile-top {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 6px;
}

.tile-name {
  font-size: 17px;
  font-weight: 700;
  line-height: 1.2;
}

.tile-quantity {
  flex: 0 0 auto;
  min-width: 28px;
  height: 28px;
  padding: 0 6px;
  border-radius: 14px;
  background: var(--color-primary);
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}

.tile-meta {
  color: var(--color-text-muted);
  font-size: 14px;
}

.tile-spacer {
  flex: 1 1 auto;
}

.tile-bottom {
  display: flex;
  flex-wrap: wrap;
  justify-content: space-between;
  align-items: baseline;
  gap: 2px 8px;
}

.tile-price {
  font-family: var(--font-display);
  font-size: 26px;
  font-weight: 700;
  color: var(--color-accent);
}

.tile-note {
  color: var(--color-text-muted);
  font-size: 13px;
}

@media (min-width: 1024px) {
  .tile-name {
    font-size: 19px;
  }

  .tile-meta {
    font-size: 15px;
  }

  .tile-price {
    font-size: 30px;
  }

  .tile-quantity {
    min-width: 32px;
    height: 32px;
    border-radius: 16px;
  }
}
</style>
