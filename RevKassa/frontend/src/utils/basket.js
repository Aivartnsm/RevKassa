// The basket of the member at the tablet, in sessionStorage: it survives moving between the buy and order views and
// is cleared by logout() with everything else. { lines: { productId: quantity }, requestId }.
// requestId is made once per basket and sent unchanged on every retry, so the server records the purchase only once
// (B11). It is replaced only when a purchase succeeded (clearBasket).
const BASKET_KEY = 'revkassa.basket'
const LAST_PURCHASE_KEY = 'revkassa.lastPurchase'

export const MAX_QUANTITY = 99

export function getBasket() {
  const stored = sessionStorage.getItem(BASKET_KEY)
  return stored ? JSON.parse(stored) : { lines: {}, requestId: null }
}

// Sets the quantity of one product (0 removes it); returns the new basket
export function setQuantity(productId, quantity) {
  const basket = getBasket()
  const limited = Math.min(MAX_QUANTITY, Math.max(0, quantity))
  if (limited === 0) {
    delete basket.lines[productId]
  } else {
    basket.lines[productId] = limited
  }
  if (basket.requestId === null) {
    basket.requestId = crypto.randomUUID()
  }
  sessionStorage.setItem(BASKET_KEY, JSON.stringify(basket))
  return basket
}

export function addOne(productId) {
  return setQuantity(productId, quantityOf(getBasket(), productId) + 1)
}

export function quantityOf(basket, productId) {
  return basket.lines[productId] || 0
}

// Drops products that are no longer for sale (hidden meanwhile); returns the new basket
export function keepOnly(productIds) {
  const basket = getBasket()
  for (const productId of Object.keys(basket.lines)) {
    if (!productIds.includes(Number(productId))) {
      delete basket.lines[productId]
    }
  }
  sessionStorage.setItem(BASKET_KEY, JSON.stringify(basket))
  return basket
}

// After a successful purchase: the next basket gets a new requestId
export function clearBasket() {
  sessionStorage.removeItem(BASKET_KEY)
}

// [{ product, quantity, lineTotalCents }] in the order of products; products not in the basket are left out
export function basketLines(basket, products) {
  return products
    .filter(product => quantityOf(basket, product.id) > 0)
    .map(product => ({
      product: product,
      quantity: quantityOf(basket, product.id),
      lineTotalCents: product.priceCents * quantityOf(basket, product.id)
    }))
}

export function basketTotalCents(lines) {
  return lines.reduce((sum, line) => sum + line.lineTotalCents, 0)
}

export function basketItemCount(lines) {
  return lines.reduce((sum, line) => sum + line.quantity, 0)
}

// The purchase the done view shows, with the local time it arrived (for the undo countdown)
export function saveLastPurchase(purchase) {
  sessionStorage.setItem(LAST_PURCHASE_KEY, JSON.stringify({ ...purchase, receivedAt: Date.now() }))
}

export function getLastPurchase() {
  const stored = sessionStorage.getItem(LAST_PURCHASE_KEY)
  return stored ? JSON.parse(stored) : null
}

// How long "Tühista see ost" stays: the server's undo window (undoableUntil − createdAt, both server time) minus
// the time since the answer arrived here. The tablet's own clock may be wrong, so it never meets server times.
export function undoMillisLeft(purchase, now = Date.now()) {
  const windowMillis = Date.parse(purchase.undoableUntil) - Date.parse(purchase.createdAt)
  return Math.max(0, windowMillis - (now - purchase.receivedAt))
}
