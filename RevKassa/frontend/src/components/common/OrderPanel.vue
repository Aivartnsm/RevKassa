<template>
  <!-- The basket with −/+ and the confirm button. variant "panel": the tablet's right-hand column; "page": the phone's
       order view, with the button in the bottom bar. -->
  <section class="order" :class="'order--' + variant" aria-label="Sinu tellimus">
    <div v-if="variant === 'panel'" class="order-header">
      <h2>Sinu tellimus</h2>
      <span class="text-muted">{{ itemCountText }}</span>
    </div>
    <div v-if="lines.length > 0" class="clear-row">
      <button type="button" class="btn-link clear-button" :disabled="isSubmitting" @click="clearAll">Tühjenda tellimus</button>
    </div>

    <div class="order-lines">
      <p v-if="lines.length === 0" class="text-muted empty">
        <template v-if="variant === 'panel'">Puuduta jooki, et see lisada. </template>
        <template v-else>Tellimus on tühi. </template>
        Ostad külalisele? Lisa ka tema jook – see läheb sinu kontole.
      </p>
      <div v-for="line in lines" :key="line.product.id" class="order-line">
        <div class="order-line-text">
          <div class="order-line-name">{{ line.product.name }}</div>
          <div class="text-muted order-line-price">
            {{ formatEuro(line.product.priceCents) }} / tk · {{ formatEuro(line.lineTotalCents) }}
          </div>
        </div>
        <button type="button" class="step-button" :aria-label="'Üks vähem: ' + line.product.name"
                :disabled="isSubmitting" @click="changeQuantity(line, -1)">−</button>
        <span class="order-line-quantity" aria-live="polite">{{ line.quantity }}</span>
        <button type="button" class="step-button" :aria-label="'Üks veel: ' + line.product.name"
                :disabled="isSubmitting || line.quantity >= maxQuantity" @click="changeQuantity(line, 1)">+</button>
      </div>
    </div>

    <div class="order-footer">
      <div class="total-row"><span>Kokku</span><span>{{ formatEuro(totalCents) }}</span></div>
      <div class="pay-choice" role="radiogroup" aria-label="Kuidas maksad?">
        <button v-for="option in paymentOptions" :key="option.value" type="button" role="radio" class="pay-option"
                :class="{ 'pay-option--active': paymentMethod === option.value }" :aria-checked="paymentMethod === option.value"
                :disabled="isSubmitting" @click="choosePaymentMethod(option.value)">{{ option.label }}</button>
      </div>
      <div class="balance-row text-muted">
        <span>{{ isCash ? 'Saldo jääb' : 'Saldo pärast' }}</span>
        <span :class="balanceAfterCents < 0 ? 'text-debt' : 'text-prepaid'">{{ formatEuro(balanceAfterCents) }}</span>
      </div>
      <p v-if="isCash && lines.length > 0" class="cash-hint">Pane {{ formatEuro(totalCents) }} sularahas kassasse.</p>
      <p v-if="variant === 'page' && lines.length > 0 && !isCash" class="text-muted guest-hint">
        Ostad külalisele? Lisa see siia – see läheb sinu kontole.
      </p>

      <div v-if="isPriceChangeShown" class="price-change" role="alertdialog" aria-labelledby="price-change-title">
        <strong id="price-change-title">Hinnad on muutunud.</strong>
        <span>Kas ostad ikka? Uus summa on {{ formatEuro(totalCents) }}.</span>
        <div class="price-change-buttons">
          <button type="button" class="btn btn-secondary" :disabled="isSubmitting" @click="isPriceChangeShown = false">Loobu</button>
          <button type="button" class="btn btn-primary" :disabled="isSubmitting || isReloading || lines.length === 0"
                  @click="submitPurchase">Jah, osta</button>
        </div>
      </div>
      <p v-else-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>

      <button v-if="variant === 'panel' && !isPriceChangeShown" type="button" class="btn btn-primary confirm-button"
              :disabled="!canConfirm" @click="submitPurchase">{{ confirmLabel }}</button>
    </div>

    <BottomBar v-if="variant === 'page' && !isPriceChangeShown">
      <button type="button" class="btn btn-primary confirm-button" :disabled="!canConfirm" @click="submitPurchase">
        {{ confirmLabel }}
      </button>
    </BottomBar>
  </section>
</template>

<script>
import PurchaseService from '@/api-services/PurchaseService'
import BottomBar from '@/components/common/BottomBar.vue'
import {
  basketItemCount, basketLines, basketTotalCents, clearBasket, MAX_QUANTITY, saveLastPurchase, setQuantity
} from '@/utils/basket'
import { getErrorMessage } from '@/utils/errorMessages'
import { formatEuro } from '@/utils/format'
import { getMemberCity, withCityBalance } from '@/utils/memberCity'
import { getSession, saveSession } from '@/utils/session'

const PAYMENT_BALANCE = 'BALANCE'
const PAYMENT_CASH = 'CASH'
const HTTP_CONFLICT = 409
const PRODUCT_NOT_AVAILABLE = 126
const PRICES_CHANGED = 127

export default {
  name: 'OrderPanel',
  components: { BottomBar },
  props: {
    // The products for sale as last loaded; prices always come from here (and in the end from the server)
    products: {
      type: Array,
      required: true
    },
    basket: {
      type: Object,
      required: true
    },
    balanceCents: {
      type: Number,
      required: true
    },
    // The parent is loading the products again after a price change or a hidden product
    isReloading: {
      type: Boolean,
      default: false
    },
    variant: {
      type: String,
      default: 'panel',
      validator: value => ['panel', 'page'].includes(value)
    }
  },
  emits: ['event-basket-changed', 'event-products-outdated', 'event-purchased'],
  data() {
    return {
      maxQuantity: MAX_QUANTITY,
      isSubmitting: false,
      isPriceChangeShown: false,
      errorMessage: '',
      // BALANCE: from the member's balance; CASH: into the cash box, the balance stays
      paymentMethod: PAYMENT_BALANCE,
      paymentOptions: [
        { value: PAYMENT_BALANCE, label: 'Saldolt' },
        { value: PAYMENT_CASH, label: 'Sularahas' }
      ]
    }
  },
  computed: {
    lines() {
      return basketLines(this.basket, this.products)
    },
    totalCents() {
      return basketTotalCents(this.lines)
    },
    itemCountText() {
      return basketItemCount(this.lines) + ' tk'
    },
    isCash() {
      return this.paymentMethod === PAYMENT_CASH
    },
    balanceAfterCents() {
      return this.isCash ? this.balanceCents : this.balanceCents - this.totalCents
    },
    canConfirm() {
      return this.lines.length > 0 && !this.isSubmitting && !this.isReloading
    },
    confirmLabel() {
      if (this.lines.length === 0) {
        return 'Lisa enne midagi'
      }
      return this.isCash ? 'Maksan ' + formatEuro(this.totalCents) + ' sularahas' : 'Võta ' + formatEuro(this.totalCents) + ' minu saldolt'
    }
  },
  methods: {
    formatEuro(cents) {
      return formatEuro(cents)
    },
    // Every line out at once; the basket keeps its requestId, so a retry of an earlier attempt stays safe
    clearAll() {
      this.errorMessage = ''
      this.isPriceChangeShown = false
      let basket = this.basket
      for (const line of this.lines) {
        basket = setQuantity(line.product.id, 0)
      }
      this.$emit('event-basket-changed', basket)
    },
    choosePaymentMethod(paymentMethod) {
      this.paymentMethod = paymentMethod
      this.errorMessage = ''
    },
    changeQuantity(line, change) {
      this.errorMessage = ''
      this.$emit('event-basket-changed', setQuantity(line.product.id, line.quantity + change))
    },
    // The same requestId on every attempt: if an earlier attempt did reach the server, it answers with that purchase
    // (200) and the member is not charged twice. expectedTotalCents is the total the member saw.
    submitPurchase() {
      this.isSubmitting = true
      this.errorMessage = ''
      this.isPriceChangeShown = false
      const city = getMemberCity()
      PurchaseService.createPurchase({
        requestId: this.basket.requestId,
        expectedTotalCents: this.totalCents,
        paymentMethod: this.paymentMethod,
        lines: this.lines.map(line => ({ productId: line.product.id, quantity: line.quantity }))
      })
        .then(response => this.completePurchase(response.data, city))
        .catch(error => this.handlePurchaseError(error))
        .finally(() => this.isSubmitting = false)
    },
    completePurchase(purchase, city) {
      clearBasket()
      saveLastPurchase({ ...purchase, city: city })
      saveSession(withCityBalance(getSession(), city, purchase.balanceCents))
      this.$emit('event-purchased', purchase)
    },
    handlePurchaseError(error) {
      if (!error.response) {
        this.errorMessage = 'Ühendus katkes. Proovi uuesti – kui ost jõudis kohale, ei võeta raha teist korda.'
        return
      }
      const apiError = error.response.data || {}
      if (error.response.status === HTTP_CONFLICT && apiError.errorCode === PRICES_CHANGED) {
        this.isPriceChangeShown = true
        this.$emit('event-products-outdated')
        return
      }
      if (apiError.errorCode === PRODUCT_NOT_AVAILABLE) {
        this.errorMessage = 'Mõni toode pole enam müügil ja võeti tellimusest välja. Kontrolli tellimust.'
        this.$emit('event-products-outdated')
        return
      }
      this.errorMessage = getErrorMessage(apiError.errorCode)
    }
  }
}
</script>

<style scoped>
.order {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.order-header {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
}

.order-header h2 {
  font-size: 30px;
}

.clear-row {
  display: flex;
  justify-content: flex-end;
}

.clear-button {
  min-height: var(--touch-min);
  padding: 0 4px;
  color: var(--color-text-muted);
}

.order--panel .clear-row {
  padding: 0 20px 4px;
}

.order-lines {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.empty {
  padding: 16px 0;
}

.order-line {
  padding: 12px;
  display: flex;
  align-items: center;
  gap: 10px;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}

.order-line-text {
  flex: 1 1 auto;
  min-width: 0;
}

.order-line-name {
  font-weight: 600;
}

.order-line-price {
  font-size: 15px;
}

.step-button {
  flex: 0 0 auto;
  width: 48px;
  height: 48px;
  border-radius: 12px;
  border: 1px solid var(--color-line-strong);
  background: var(--color-surface-raised);
  color: var(--color-text);
  font-size: 24px;
  font-weight: 700;
  touch-action: manipulation;
}

.step-button:disabled {
  opacity: 0.4;
}

.order-line-quantity {
  min-width: 26px;
  text-align: center;
  font-size: 21px;
  font-weight: 700;
}

.pay-choice {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
  padding: 4px;
  border-radius: var(--radius-md);
  background: var(--color-surface-raised);
}

.pay-option {
  min-height: var(--touch-min);
  border-radius: var(--radius-sm);
  border: 0;
  background: transparent;
  color: var(--color-text-muted);
  font-size: 16px;
  font-weight: 700;
  touch-action: manipulation;
}

.pay-option--active {
  background: var(--color-primary);
  color: var(--color-text);
}

.cash-hint {
  padding: 10px 12px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-gold);
  font-weight: 600;
}

.order-footer {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.total-row {
  display: flex;
  justify-content: space-between;
  font-size: 24px;
  font-weight: 700;
}

.balance-row {
  display: flex;
  justify-content: space-between;
}

.balance-row span:last-child {
  font-weight: 600;
}

.guest-hint {
  font-size: 15px;
}

.confirm-button {
  width: 100%;
}

.price-change {
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  border-radius: var(--radius-md);
  border: 1px solid var(--color-gold);
  background: var(--color-surface-raised);
}

.price-change-buttons {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

/* Tablet: the panel fills the right-hand column, lines scroll and the footer stays at the bottom */
.order--panel {
  height: 100%;
  gap: 0;
}

.order--panel .order-header {
  padding: 20px 20px 10px;
}

.order--panel .order-lines {
  flex: 1 1 auto;
  min-height: 0;
  overflow-y: auto;
  padding: 0 20px 12px;
}

.order--panel .order-footer {
  padding: 16px 20px 20px;
  border-top: 1px solid var(--color-line);
}

.order--page .order-footer {
  padding: 14px;
  border-radius: 14px;
  border: 1px solid var(--color-line);
  background: var(--color-surface);
}
</style>
