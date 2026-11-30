<template>
  <!-- One drink in the buy view: a tap adds one to the basket -->
  <button type="button" class="product-tile" :class="{ 'product-tile--in-basket': quantity > 0 }"
          :aria-label="ariaLabel" @click="$emit('event-add', product)">
    <span class="tile-text">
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
    </span>
    <span v-if="imageUrl" class="tile-image">
      <img :src="imageUrl" alt="" loading="lazy" draggable="false" @error="imageFailed = true">
    </span>
  </button>
</template>

<script>
import { formatEuro } from '@/utils/format'
import { productImageUrl } from '@/utils/products'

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
  data() {
    return {
      // A picture that does not load (e.g. removed meanwhile) leaves the tile as it was without one
      imageFailed: false
    }
  },
  computed: {
    imageUrl() {
      return this.imageFailed ? null : productImageUrl(this.product)
    },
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
  },
  watch: {
    'product.imageVersion'() {
      this.imageFailed = false
    }
  }
}
</script>

<style scoped>
.product-tile {
  min-height: 132px;
  padding: 12px;
  display: flex;
  gap: 8px;
  text-align: left;
  border-radius: 14px;
  border: 2px solid var(--color-line);
  background: var(--color-surface);
  color: var(--color-text);
  touch-action: manipulation;
}

.tile-text {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

/* The picture on the right, as tall as the tile allows, never stretched */
.tile-image {
  flex: 0 0 52px;
  display: flex;
  align-items: center;
  justify-content: center;
  pointer-events: none;
}

.tile-image img {
  max-width: 100%;
  max-height: 104px;
  object-fit: contain;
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
  .tile-image {
    flex-basis: 76px;
  }

  .tile-image img {
    max-height: 112px;
  }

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
