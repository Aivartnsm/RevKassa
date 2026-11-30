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

// Today in club time as "YYYY-MM-DD"
export function todayInTallinn(now = new Date()) {
  return tallinnDay(now)
}

// A date-time field ("2026-12-12T19:00", club time) → ISO with the Tallinn offset of that moment
// ("2026-12-12T19:00:00+02:00"; in summer +03:00)
export function tallinnLocalToIso(local) {
  const [day, time] = local.split('T')
  const [year, month, date] = day.split('-').map(Number)
  const [hours, minutes] = time.split(':').map(Number)
  const asIfUtc = Date.UTC(year, month - 1, date, hours, minutes)
  // The offset at the guessed moment, then once more at the corrected one (matters only around the DST switch)
  let offsetMinutes = tallinnOffsetMinutes(asIfUtc)
  offsetMinutes = tallinnOffsetMinutes(asIfUtc - offsetMinutes * 60000)
  const sign = offsetMinutes >= 0 ? '+' : '-'
  const absolute = Math.abs(offsetMinutes)
  return day + 'T' + time.slice(0, 5) + ':00' + sign + String(Math.floor(absolute / 60)).padStart(2, '0') + ':'
    + String(absolute % 60).padStart(2, '0')
}

// ISO from the API → a date-time field value in club time
export function isoToTallinnLocal(iso) {
  const parts = Object.fromEntries(new Intl.DateTimeFormat('en-CA', {
    timeZone: TIME_ZONE, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23'
  }).formatToParts(new Date(iso)).map(part => [part.type, part.value]))
  return parts.year + '-' + parts.month + '-' + parts.day + 'T' + parts.hour + ':' + parts.minute
}

function tallinnOffsetMinutes(epochMillis) {
  const name = new Intl.DateTimeFormat('en-US', { timeZone: TIME_ZONE, timeZoneName: 'longOffset' })
    .formatToParts(new Date(epochMillis)).find(part => part.type === 'timeZoneName').value
  const match = /GMT([+-])(\d{2}):(\d{2})/.exec(name)
  if (!match) {
    return 0
  }
  const minutes = Number(match[2]) * 60 + Number(match[3])
  return match[1] === '-' ? -minutes : minutes
}

// "2026-12-01" + 7 → "2026-12-08"
export function addDaysToDay(day, days) {
  return addDays(day, days)
}
