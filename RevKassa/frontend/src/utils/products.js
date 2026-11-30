// The status shown for a product in the admin lists (mockup: Admin and AdminMobile)
export const PRODUCT_STATUS = {
  HIDDEN: { label: 'Peidetud', tone: 'muted' },
  RECOUNT: { label: 'Loe üle', tone: 'danger' },
  LOW: { label: 'Vähe', tone: 'brand' },
  OK: { label: 'Korras', tone: 'neutral' }
}

// Negative stock means sales outran the recorded deliveries: the stock must be counted again
export function productStatus(product) {
  if (!product.active) {
    return PRODUCT_STATUS.HIDDEN
  }
  if (product.stockQty < 0) {
    return PRODUCT_STATUS.RECOUNT
  }
  return product.stockQty <= product.lowStockThreshold ? PRODUCT_STATUS.LOW : PRODUCT_STATUS.OK
}

// The same order as the backend list: sort order, then name, then id
export function compareProducts(first, second) {
  return first.sortOrder - second.sortOrder || first.name.localeCompare(second.name, 'et') || first.id - second.id
}

// PUT body from a loaded product; changes overrides fields (e.g. { active: false }). The loaded version goes along.
export function toProductUpdateRequest(product, changes = {}) {
  return {
    name: product.name,
    style: product.style,
    volumeMl: product.volumeMl,
    priceCents: product.priceCents,
    costCents: product.costCents,
    lowStockThreshold: product.lowStockThreshold,
    sortOrder: product.sortOrder,
    active: product.active,
    version: product.version,
    ...changes
  }
}

// The picture's address, or null when the product has none. The version makes a new picture a new address,
// so the browser's cached copy of the old one is never shown.
export function productImageUrl(product) {
  if (product.imageVersion === null || product.imageVersion === undefined) {
    return null
  }
  return '/api/products/' + product.id + '/image?v=' + product.imageVersion
}

// The longest side of a picture before upload: the server shrinks it further, this keeps a phone photo small
export const UPLOAD_MAX_SIDE = 1024

// The size a picture is drawn at before upload: never larger than it is
export function fitWithin(width, height, maxSide) {
  const scale = Math.min(1, maxSide / Math.max(width, height))
  return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)) }
}
