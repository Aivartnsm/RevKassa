<template>
  <!-- Desktop: table with show/hide switch and edit button -->
  <div class="table-card products-desktop">
    <table class="data-table">
      <thead>
        <tr>
          <th>Toode</th>
          <th>Stiil</th>
          <th>Maht</th>
          <th class="num">Hind</th>
          <th class="num">Laos</th>
          <th>Olek</th>
          <th>Ostuvaates</th>
          <th v-if="canEdit"><span class="visually-hidden">Muuda</span></th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="product in products" :key="product.id">
          <!-- The product page has the picture, delivery, count and write-off -->
          <td>
            <router-link :to="{ name: 'admin-product', params: { id: product.id } }" class="product-link">
              <span class="product-thumb" aria-hidden="true"><ProductFigure :product="product" /></span>
              <span class="product-name">{{ product.name }}</span>
            </router-link>
          </td>
          <td class="text-muted">{{ product.style || '—' }}</td>
          <td class="text-muted">{{ sizeOf(product) }}</td>
          <td class="num">{{ formatEuro(product.priceCents) }}</td>
          <td class="num stock">{{ product.stockQty }}</td>
          <td><StatusPill v-bind="statusOf(product)" /></td>
          <td>
            <span v-if="!canEdit" class="text-muted">{{ product.active ? 'Nähtav' : 'Peidetud' }}</span>
            <button v-else type="button" class="visibility-toggle" :class="{ 'visibility-toggle--on': product.active }"
                    :aria-pressed="product.active" :disabled="togglingId === product.id"
                    :aria-label="(product.active ? 'Peida ostuvaatest: ' : 'Näita ostuvaates: ') + product.name"
                    @click="$emit('event-toggle', product)">
              {{ product.active ? 'Nähtav' : 'Peidetud' }}
            </button>
          </td>
          <td v-if="canEdit" class="num">
            <button type="button" class="btn btn-secondary btn-small" :aria-label="'Muuda: ' + product.name"
                    @click="$emit('event-edit', product)">Muuda</button>
          </td>
        </tr>
      </tbody>
    </table>
  </div>

  <!-- Phone: one row per product, the detail page has delivery, count, write-off and editing -->
  <ul class="products-phone">
    <li v-for="product in products" :key="product.id">
      <router-link :to="{ name: 'admin-product', params: { id: product.id } }" class="product-row">
        <span class="product-row-main">
          <span class="product-name">{{ product.name }}</span>
          <span class="text-muted product-row-meta">{{ formatEuro(product.priceCents) }} · {{ sizeOf(product) }}</span>
        </span>
        <span class="product-row-stock">
          <span class="stock">{{ product.stockQty }}</span>
          <StatusPill v-bind="statusOf(product)" />
        </span>
      </router-link>
    </li>
  </ul>
</template>

<script>
import ProductFigure from '@/components/common/ProductFigure.vue'
import StatusPill from '@/components/common/StatusPill.vue'
import { formatEuro } from '@/utils/format'
import { productStatus } from '@/utils/products'

export default {
  name: 'ProductsTable',
  components: { ProductFigure, StatusPill },
  props: {
    products: {
      type: Array,
      required: true
    },
    canEdit: {
      type: Boolean,
      default: true
    },
    // The product whose show/hide change is being saved
    togglingId: {
      type: Number,
      default: null
    }
  },
  emits: ['event-edit', 'event-toggle'],
  methods: {
    formatEuro(cents) {
      return formatEuro(cents)
    },
    sizeOf(product) {
      return product.volumeMl ? product.volumeMl + ' ml' : '—'
    },
    statusOf(product) {
      return productStatus(product)
    }
  }
}
</script>

<style scoped>
.product-link {
  display: inline-flex;
  align-items: center;
  gap: 12px;
  color: var(--color-text);
  text-decoration: none;
}

.product-link:hover .product-name {
  color: var(--color-accent);
  text-decoration: underline;
}

/* The product as it stands on the shelf, small: shows at once which ones still have no photo */
.product-thumb {
  --shelf-scale: 0.22;
  width: 34px;
  height: 56px;
  display: inline-flex;
  align-items: flex-end;
  justify-content: center;
  flex: 0 0 auto;
}

.data-table {
  min-width: 800px;
}

.product-name {
  font-weight: 600;
}

.stock {
  font-weight: 700;
}

.btn-small {
  min-height: 40px;
  padding: 0 14px;
}

.visibility-toggle {
  min-height: 36px;
  min-width: 92px;
  padding: 0 12px;
  border-radius: 999px;
  border: 1px solid var(--color-line-strong);
  background: transparent;
  color: var(--color-text-muted);
  font-weight: 600;
}

.visibility-toggle--on {
  border-color: var(--color-accent);
  color: #BDEBCB;
}

.products-phone {
  display: none;
  margin: 0;
  padding: 0;
  list-style: none;
  flex-direction: column;
  gap: 8px;
}

.product-row {
  min-height: 64px;
  padding: 12px 14px;
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 12px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-line);
  background: var(--color-surface);
  color: var(--color-text);
  text-decoration: none;
}

.product-row:hover {
  color: var(--color-text);
  background: var(--color-surface-raised);
}

.product-row-main,
.product-row-stock {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.product-row-stock {
  align-items: flex-end;
}

.product-row-meta {
  font-size: 14px;
  font-weight: 400;
}

.product-row-stock .stock {
  font-size: 20px;
}

@media (max-width: 767px) {
  .products-desktop {
    display: none;
  }

  .products-phone {
    display: flex;
  }
}
</style>
