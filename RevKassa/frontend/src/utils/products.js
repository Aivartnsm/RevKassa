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
    shape: product.shape,
    labelColor: product.labelColor,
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

// How a product is drawn on the shelf when it has no picture (B48)
export const SHAPE_BOTTLE = 'BOTTLE'
export const SHAPE_CAN = 'CAN'
export const SHAPE_LABELS = { BOTTLE: 'Pudel', CAN: 'Purk' }
// A label without a chosen colour
export const DEFAULT_LABEL_COLOR = '#5B6560'

// Text on the drawn label: dark on a light label, white on a dark one (relative luminance, as in WCAG)
export function labelTextColor(labelColor) {
  const hex = /^#[0-9a-f]{6}$/i.test(labelColor || '') ? labelColor : DEFAULT_LABEL_COLOR
  const channels = [1, 3, 5].map(start => parseInt(hex.slice(start, start + 2), 16) / 255)
    .map(value => (value <= 0.03928 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4))
  const luminance = 0.2126 * channels[0] + 0.7152 * channels[1] + 0.0722 * channels[2]
  // Where black and white text have the same contrast
  return luminance > 0.179 ? '#141917' : '#FFFFFF'
}

// The word of a product name most likely to name its picture: "A. Le Coq Premium" → "Premium"
export function longestWord(name) {
  return (name || '').split(/[^\p{L}\p{N}]+/u).reduce((longest, word) => (word.length > longest.length ? word : longest), '')
}

// The longest side of a picture before upload: the server shrinks it further, this keeps a phone photo small
export const UPLOAD_MAX_SIDE = 1024

// The size a picture is drawn at before upload: never larger than it is
export function fitWithin(width, height, maxSide) {
  const scale = Math.min(1, maxSide / Math.max(width, height))
  return { width: Math.max(1, Math.round(width * scale)), height: Math.max(1, Math.round(height * scale)) }
}
