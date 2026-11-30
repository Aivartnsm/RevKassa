// Quick ranges for the sales report, as "YYYY-MM-DD" days in club time (Europe/Tallinn). The server counts both days
// fully. "Kõik" sends no dates at all.
const TIME_ZONE = 'Europe/Tallinn'

export const RANGE_PRESETS = [
  { id: 'today', label: 'Täna' },
  { id: 'yesterday', label: 'Eile' },
  { id: 'thisMonth', label: 'See kuu' },
  { id: 'lastMonth', label: 'Eelmine kuu' },
  { id: 'yearToDate', label: 'Aasta algusest' },
  { id: 'all', label: 'Kõik' }
]

// { from, to }; empty strings for "all"
export function presetRange(presetId, now = new Date()) {
  const today = tallinnDay(now)
  switch (presetId) {
    case 'today':
      return { from: today, to: today }
    case 'yesterday': {
      const yesterday = addDays(today, -1)
      return { from: yesterday, to: yesterday }
    }
    case 'thisMonth':
      return { from: today.slice(0, 8) + '01', to: today }
    case 'lastMonth': {
      const lastDayOfLastMonth = addDays(today.slice(0, 8) + '01', -1)
      return { from: lastDayOfLastMonth.slice(0, 8) + '01', to: lastDayOfLastMonth }
    }
    case 'yearToDate':
      return { from: today.slice(0, 4) + '-01-01', to: today }
    case 'all':
      return { from: '', to: '' }
    default:
      throw new Error('Unknown range: ' + presetId)
  }
}

// The preset whose dates these are, or null when the admin typed other dates
export function matchingPreset(range, now = new Date()) {
  const preset = RANGE_PRESETS.find(candidate => {
    const candidateRange = presetRange(candidate.id, now)
    return candidateRange.from === range.from && candidateRange.to === range.to
  })
  return preset ? preset.id : null
}

// The calendar day in Tallinn: the admin's "today", whatever the computer's own time zone
function tallinnDay(date) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: TIME_ZONE, year: 'numeric', month: '2-digit', day: '2-digit' }).format(date)
}

// Calendar arithmetic on "YYYY-MM-DD" strings, done in UTC so daylight saving never shifts the day
function addDays(day, days) {
  const date = new Date(day + 'T00:00:00Z')
  date.setUTCDate(date.getUTCDate() + days)
  return date.toISOString().slice(0, 10)
}

// The current month in club time as "YYYY-MM" (Java YearMonth)
export function currentMonth(now = new Date()) {
  return tallinnDay(now).slice(0, 7)
}

// "2026-11" + 2 → "2027-01"; negative goes back
export function addMonths(yearMonth, months) {
  const [year, month] = yearMonth.split('-').map(Number)
  const index = year * 12 + (month - 1) + months
  return Math.floor(index / 12) + '-' + String(index % 12 + 1).padStart(2, '0')
}
