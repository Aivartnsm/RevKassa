// Money and dates are formatted only through these functions, so every screen shows them the same way.

const TIME_ZONE = 'Europe/Tallinn'
const DATE_ONLY = /^\d{4}-\d{2}-\d{2}$/

const euroFormat = new Intl.NumberFormat('et-EE', { style: 'currency', currency: 'EUR' })

const dateFormats = {
  date: { day: '2-digit', month: '2-digit', year: 'numeric' },
  short: { day: 'numeric', month: 'short' },
  time: { hour: '2-digit', minute: '2-digit' }
}

/**
 * Formats an amount in cents as euros: 2740 → "27,40 €", -2740 → "−27,40 €".
 * The space before € is a non-breaking space, so the amount never wraps away from its sign.
 */
export function formatEuro(cents) {
  return euroFormat.format(cents / 100)
}

// "2,50", "2.5", "2", " 2,50 € ": up to two decimals, comma or dot, no thousands separators
const EURO_INPUT = /^(\d+)(?:[.,](\d{1,2}))?$/

/**
 * Reads a euro amount typed by the admin into cents: "2,50" → 250, "2.5" → 250, "2" → 200, "0" → 0.
 * Returns null when the text is not a plain non-negative amount ("", "-1", "2,505", "abc").
 */
export function parseEuroInput(text) {
  const match = EURO_INPUT.exec(String(text).replace('€', '').trim())
  if (!match) {
    return null
  }
  const decimals = (match[2] || '').padEnd(2, '0')
  return Number(match[1]) * 100 + Number(decimals)
}

/**
 * Like parseEuroInput, but a leading minus is allowed (balance corrections): "-5,00" → -500, "−5" → -500, "5" → 500.
 */
export function parseSignedEuroInput(text) {
  const trimmed = String(text).trim()
  const isNegative = trimmed.startsWith('-') || trimmed.startsWith('−')
  const cents = parseEuroInput(isNegative ? trimmed.slice(1) : trimmed)
  if (cents === null) {
    return null
  }
  return isNegative ? -cents : cents
}

/**
 * Reads a whole number typed into a quantity field: "12" → 12, " 3 " → 3. Returns null for "", "-1", "1,5", "abc".
 */
export function parseWholeNumberInput(text) {
  const trimmed = String(text).trim()
  return /^\d+$/.test(trimmed) ? Number(trimmed) : null
}

/**
 * The other way round, for prefilling an input: 250 → "2,50". null stays "" (empty field).
 */
export function centsToEuroInput(cents) {
  if (cents === null || cents === undefined) {
    return ''
  }
  return (cents / 100).toFixed(2).replace('.', ',')
}

/**
 * Groups an IBAN by four for reading and copying: "EE382200221020145685" → "EE38 2200 2210 2014 5685".
 */
export function formatIban(iban) {
  if (!iban) {
    return ''
  }
  return iban.replace(/\s+/g, '').toUpperCase().replace(/(.{4})(?=.)/g, '$1 ')
}

// Month names are spelled out here: browsers differ in how they shorten a month shown without a day (Chromium
// writes "oktoober" for the short form), and the report must read "okt 34 · nov 28" everywhere.
const MONTHS_SHORT = ['jaan', 'veebr', 'märts', 'apr', 'mai', 'juuni', 'juuli', 'aug', 'sept', 'okt', 'nov', 'dets']
const MONTHS_LONG = ['jaanuar', 'veebruar', 'märts', 'aprill', 'mai', 'juuni', 'juuli', 'august', 'september', 'oktoober',
  'november', 'detsember']

/**
 * A month from the API ("2026-11", Java YearMonth): 'short' → "nov", 'long' → "november 2026".
 */
export function formatMonth(yearMonth, style = 'short') {
  const [year, month] = yearMonth.split('-').map(Number)
  return style === 'long' ? MONTHS_LONG[month - 1] + ' ' + year : MONTHS_SHORT[month - 1]
}

/**
 * Estonian singular or plural by count: plural(1, 'liige', 'liiget') → "1 liige", plural(3, ...) → "3 liiget".
 */
export function plural(count, singular, pluralForm) {
  return count + ' ' + (count === 1 ? singular : pluralForm)
}

/**
 * Formats a date from the API in Tallinn time.
 * value: "2026-10-16" (a calendar date) or an ISO date-time such as "2026-10-16T19:30:00+03:00".
 * style: "date" → "16.10.2026", "short" → "16. okt", "dateTime" → "16.10.2026 19:30".
 */
export function formatDate(value, style = 'date') {
  if (style === 'dateTime') {
    return formatPart(value, 'date') + ' ' + formatPart(value, 'time')
  }
  return formatPart(value, style)
}

function formatPart(value, style) {
  const options = dateFormats[style]
  if (!options) {
    throw new Error('Unknown date style: ' + style)
  }
  return new Intl.DateTimeFormat('et-EE', { ...options, timeZone: timeZoneFor(value) }).format(toDate(value))
}

// A calendar date has no time zone: read and print it as UTC so it never moves to the previous or next day
function timeZoneFor(value) {
  return isDateOnly(value) ? 'UTC' : TIME_ZONE
}

function toDate(value) {
  return isDateOnly(value) ? new Date(value + 'T00:00:00Z') : new Date(value)
}

function isDateOnly(value) {
  return typeof value === 'string' && DATE_ONLY.test(value)
}
