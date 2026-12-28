<template>
  <main v-if="purchase" class="done-page">
    <template v-if="isReversed">
      <h1>Ost tühistatud</h1>
      <p v-if="isCash" class="done-total">Võta {{ formatEuro(purchase.totalCents) }} kassast tagasi</p>
      <p v-else class="done-total">{{ formatEuro(purchase.totalCents) }} tagastati sinu saldole</p>
    </template>
    <template v-else>
      <h1>Terviseks, {{ firstName }}!</h1>
      <p v-if="isCash" class="done-total">Pane {{ formatEuro(purchase.totalCents) }} sularahas kassasse</p>
      <p v-else class="done-total">{{ formatEuro(purchase.totalCents) }} võeti sinu saldolt</p>
    </template>
    <p class="text-muted">{{ linesText }}</p>
    <p class="done-balance">
      Saldo nüüd{{ cityText }} <span :class="purchase.balanceCents < 0 ? 'text-debt' : 'text-prepaid'">{{ formatEuro(purchase.balanceCents) }}</span>
    </p>

    <div class="done-actions">
      <router-link :to="{ name: 'buy' }" class="btn btn-secondary">Osta veel</router-link>
      <button type="button" class="btn btn-primary" @click="logOut">Valmis, logi mind välja</button>
      <template v-if="canUndo">
        <button type="button" class="btn btn-link undo-button" :disabled="isUndoing" @click="undo">Tühista see ost</button>
        <p class="text-muted undo-hint">Ostu saab tühistada 10 minuti jooksul.</p>
      </template>
      <p v-if="errorMessage" class="form-error" role="alert">{{ errorMessage }}</p>
    </div>
  </main>
</template>

<script>
import PurchaseService from '@/api-services/PurchaseService'
import { getLastPurchase, saveLastPurchase, undoMillisLeft } from '@/utils/basket'
import { getErrorMessage, getErrorMessageFor } from '@/utils/errorMessages'
import { formatEuro } from '@/utils/format'
import { purchaseLinesText } from '@/utils/members'
import { getMemberCity, memberBalances, withCityBalance } from '@/utils/memberCity'
import { getSession, logout, saveSession } from '@/utils/session'

const REVERSED = 'REVERSED'
const PURCHASE_ALREADY_REVERSED = 128
const UNDO_WINDOW_PASSED = 129

export default {
  name: 'DoneView',
  data() {
    return {
      purchase: getLastPurchase(),
      isUndoWindowOpen: false,
      undoTimerId: null,
      isUndoing: false,
      errorMessage: ''
    }
  },
  computed: {
    firstName() {
      const session = getSession()
      return session ? session.displayName.split(' ')[0] : ''
    },
    isReversed() {
      return this.purchase.status === REVERSED
    },
    // Purchases saved before cash existed have no paymentMethod: they were all from the balance
    isCash() {
      return this.purchase.paymentMethod === 'CASH'
    },
    linesText() {
      return purchaseLinesText(this.purchase.lines)
    },
    // Named only for a member with balances in several cities
    cityText() {
      return this.purchase.city && memberBalances().length > 1 ? ' (' + this.purchase.city.cityName + ')' : ''
    },
    canUndo() {
      return this.isUndoWindowOpen && !this.isReversed
    }
  },
  methods: {
    formatEuro(cents) {
      return formatEuro(cents)
    },
    logOut() {
      logout()
    },
    undo() {
      this.isUndoing = true
      this.errorMessage = ''
      PurchaseService.undoPurchase(this.purchase.purchaseId)
        .then(response => this.showReversed(response.data))
        .catch(error => this.handleUndoError(error))
        .finally(() => this.isUndoing = false)
    },
    showReversed(reversedPurchase) {
      // The answer does not name the city: it is the one the purchase was made in
      const city = this.purchase.city || getMemberCity()
      saveLastPurchase({ ...reversedPurchase, city: city })
      this.purchase = getLastPurchase()
      saveSession(withCityBalance(getSession(), city, reversedPurchase.balanceCents))
    },
    handleUndoError(error) {
      const errorCode = error.response && (error.response.data || {}).errorCode
      if (errorCode === UNDO_WINDOW_PASSED || errorCode === PURCHASE_ALREADY_REVERSED) {
        this.isUndoWindowOpen = false
      }
      this.errorMessage = error.response ? getErrorMessage(errorCode) : getErrorMessageFor(error)
    },
    // Hidden when the server's 10 minutes are over (undoableUntil), counted without the tablet's own clock
    startUndoWindow() {
      const millisLeft = undoMillisLeft(this.purchase)
      this.isUndoWindowOpen = millisLeft > 0
      if (millisLeft > 0) {
        this.undoTimerId = setTimeout(() => this.isUndoWindowOpen = false, millisLeft)
      }
    }
  },
  beforeMount() {
    if (this.purchase === null) {
      this.$router.replace({ name: 'buy' })
      return
    }
    this.startUndoWindow()
  },
  beforeUnmount() {
    clearTimeout(this.undoTimerId)
  }
}
</script>

<style scoped>
.done-page {
  max-width: 480px;
  min-height: calc(100dvh - 140px);
  margin: 0 auto;
  padding: 24px 20px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  align-items: center;
  gap: 10px;
  text-align: center;
}

h1 {
  font-size: 38px;
}

.done-total {
  font-size: 20px;
  font-weight: 600;
}

.done-balance {
  font-size: 18px;
}

.done-balance span {
  font-weight: 700;
}

.done-actions {
  width: 100%;
  margin-top: 16px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.undo-button {
  min-height: var(--touch-min);
}

.undo-hint {
  font-size: 14px;
}
</style>
