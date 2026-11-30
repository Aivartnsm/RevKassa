// Labels and fee rules for events (B28–B30), shared by the admin and member views

export const EVENT_STATUS = {
  DRAFT: { label: 'Mustand', tone: 'muted' },
  PUBLISHED: { label: 'Avaldatud', tone: 'brand' },
  CLOSED: { label: 'Lõppenud', tone: 'neutral' },
  CANCELLED: { label: 'Tühistatud', tone: 'danger' }
}

// In the order the budget lists them
export const BUDGET_CATEGORIES = {
  DRINKS: 'Joogid',
  SNACKS: 'Snäkid',
  FOOD: 'Toit',
  ENTERTAINMENT: 'Meelelahutus',
  VENUE: 'Ruum',
  DECORATION: 'Kaunistus',
  OTHER: 'Muu'
}

// The price period in force on a day ("YYYY-MM-DD"): the latest one that has started. The period without a date
// applies before the first dated one; with none, null (free).
export function periodOn(periods, day) {
  const started = periods.filter(period => period.validFrom === null || period.validFrom <= day)
  if (started.length === 0) {
    return null
  }
  return started.reduce((latest, period) => (latestStart(latest) > latestStart(period) ? latest : period))
}

// A level's fee in a period; 0 when the period or the level is missing
export function feeInPeriod(period, levelId) {
  if (period === null) {
    return 0
  }
  const fee = period.fees.find(candidate => candidate.levelId === levelId)
  return fee ? fee.amountCents : 0
}

function latestStart(period) {
  return period.validFrom === null ? '' : period.validFrom
}
