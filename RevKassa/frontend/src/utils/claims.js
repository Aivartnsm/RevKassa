import { addDaysToDay, todayInTallinn } from '@/utils/dateRanges'
import { centsToEuroInput, parseSignedEuroInput } from '@/utils/format'

// A claim is due this many days after its date (the server's revkassa.claim.due-days)
export const DUE_DAYS = 21
// As many as the server takes at a time
export const MAX_CLAIMS = 200

export const MAX_AMOUNT_CENTS = 10000000
const FIRST_DATE = '1990-01-01'
const LAST_DATE = '2100-12-31'
const YEAR_MONTH = /^\d{4}-(0[1-9]|1[0-2])$/

export const CLAIM_VIEWS = [
  { value: 'ALL', label: 'Kõik' },
  { value: 'OPEN', label: 'Tasumata' },
  { value: 'SETTLED', label: 'Täidetud' }
]

export const CLAIM_STATUSES = {
  OPEN: { label: 'Tasumata', tone: 'danger' },
  PARTLY_SETTLED: { label: 'Osaliselt tasutud', tone: 'warning' },
  SETTLED: { label: 'Tasutud', tone: 'brand' }
}

const COLUMNS = {
  member: { key: 'member', label: 'Liige', sort: 'MEMBER' },
  description: { key: 'description', label: 'Mis', sort: 'DESCRIPTION' },
  amount: { key: 'amount', label: 'Summa', sort: 'AMOUNT', isNumber: true },
  claimDate: { key: 'claimDate', label: 'Kuupäev', sort: 'CLAIM_DATE' },
  dueDate: { key: 'dueDate', label: 'Tähtaeg', sort: 'DUE_DATE' },
  running: { key: 'running', label: 'Nõutud kokku', isNumber: true },
  remaining: { key: 'remaining', label: 'Jääk', sort: 'REMAINING', isNumber: true },
  status: { key: 'status', label: 'Staatus' },
  source: { key: 'source', label: 'Allikas', sort: 'SOURCE' },
  transactionType: { key: 'transactionType', label: 'Tehinguliik' },
  month: { key: 'month', label: 'Tunnus' },
  settledOn: { key: 'settledOn', label: 'Tasutud', sort: 'SETTLED_ON' },
  settledMonth: { key: 'settledMonth', label: 'Tasumise kuu' }
}

// The columns of the treasurer's sheets "Nõuded", "Tasumata nõuded" and "Täidetud nõuded"
const VIEW_COLUMNS = {
  ALL: ['member', 'amount', 'description', 'claimDate', 'dueDate', 'running', 'remaining', 'status', 'source', 'transactionType'],
  OPEN: ['member', 'amount', 'description', 'claimDate', 'remaining', 'status', 'dueDate'],
  SETTLED: ['description', 'month', 'member', 'claimDate', 'amount', 'settledOn', 'settledMonth']
}

export function claimColumns(view) {
  return VIEW_COLUMNS[view].map(key => COLUMNS[key])
}

// The statuses to choose from in a view; none where every row has the same one
export function statusesOf(view) {
  if (view === 'SETTLED') {
    return []
  }
  return view === 'OPEN' ? ['OPEN', 'PARTLY_SETTLED'] : ['OPEN', 'PARTLY_SETTLED', 'SETTLED']
}

// Query parameters without the empty filters. A half-typed month is left out (Firefox has no month field)
export function claimParams(filters) {
  const params = { view: filters.view }
  if (YEAR_MONTH.test(filters.month)) {
    params.month = filters.month
  }
  ['memberId', 'status', 'source', 'search'].filter(name => filters[name]).forEach(name => params[name] = filters[name])
  if (filters.sort) {
    params.sort = filters.sort
    params.descending = filters.descending
  }
  return params
}

// A click on a column heading: ascending, descending, then the view's own order again
export function nextSort(current, column) {
  if (current.sort !== column) {
    return { sort: column, descending: false }
  }
  return current.descending ? { sort: '', descending: false } : { sort: column, descending: true }
}

export function isOverdue(claim, today) {
  return claim.remainingCents > 0 && claim.dueDate < today
}

export function dueDateFor(claimDate) {
  return claimDate ? addDaysToDay(claimDate, DUE_DAYS) : ''
}

// claim = null: a new one
export function claimFormFor(claim, today) {
  if (!claim) {
    return { memberIds: [], amount: '', description: '', claimDate: today, dueDate: dueDateFor(today), source: '', transactionType: '', note: '' }
  }
  return {
    memberIds: [claim.memberId],
    amount: centsToEuroInput(claim.amountCents),
    description: claim.description,
    claimDate: claim.claimDate,
    dueDate: claim.dueDate,
    source: claim.source || '',
    transactionType: claim.transactionType || '',
    note: claim.note || '',
    cityId: claim.cityId
  }
}

// The due date follows the claim date until someone sets another one
export function withClaimDate(form, claimDate) {
  const follows = form.dueDate === '' || form.dueDate === dueDateFor(form.claimDate)
  return { ...form, claimDate: claimDate, dueDate: follows ? dueDateFor(claimDate) : form.dueDate }
}

// { field, message } of the first mistake, or null
export function findClaimProblem(form) {
  if (form.memberIds.length === 0) {
    return { field: 'members', message: 'Vali liige.' }
  }
  if (form.memberIds.length > MAX_CLAIMS) {
    return { field: 'members', message: 'Korraga saab lisada kuni ' + MAX_CLAIMS + ' nõuet. Eemalda mõned liikmed.' }
  }
  const amountCents = parseSignedEuroInput(form.amount)
  if (amountCents === null || Math.abs(amountCents) > MAX_AMOUNT_CENTS) {
    return { field: 'amount', message: 'Sisesta summa eurodes, nt 15 või −5,50. Lubatud on ka 0.' }
  }
  if (form.description.trim() === '') {
    return { field: 'description', message: 'Kirjuta, mille eest nõue on.' }
  }
  if (!isInRange(form.claimDate)) {
    return { field: 'claimDate', message: 'Kontrolli kuupäeva.' }
  }
  // Empty = the server counts it from the date
  if (form.dueDate !== '' && !isInRange(form.dueDate)) {
    return { field: 'dueDate', message: 'Kontrolli tähtaega.' }
  }
  return null
}

// One claim of the form for the member; each gets the whole amount
export function claimRequest(form, memberId) {
  return {
    memberId: memberId,
    amountCents: parseSignedEuroInput(form.amount),
    description: form.description.trim(),
    claimDate: form.claimDate,
    dueDate: form.dueDate || null,
    source: form.source.trim() || null,
    transactionType: form.transactionType.trim() || null,
    note: form.note.trim() || null
  }
}

// Kept from a claim just added, so the next one is quick to enter
export function formAfterAdding(form) {
  return { ...form, memberIds: [], amount: '' }
}

// The day a payment reached the bank: '' or what is wrong with it
export function receiptDateProblem(date, today = todayInTallinn()) {
  if (!isInRange(date)) {
    return 'Kontrolli laekumise kuupäeva.'
  }
  return date > today ? 'Laekumise kuupäev ei saa olla tulevikus.' : ''
}

// Also for a receipt's date; ISO dates compare as text
export function isInRange(date) {
  return date >= FIRST_DATE && date <= LAST_DATE
}
