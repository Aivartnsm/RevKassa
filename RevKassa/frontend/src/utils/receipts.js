import { isInRange, MAX_AMOUNT_CENTS } from '@/utils/claims'
import { addDaysToDay } from '@/utils/dateRanges'
import { centsToEuroInput, parseSignedEuroInput } from '@/utils/format'

// The same amount from the same payer this many days before or after may be the same transfer entered twice
export const DUPLICATE_DAYS = 7
// The filter's choice for receipts without a member
export const UNKNOWN_PAYER = 'UNKNOWN'

const YEAR_MONTH = /^\d{4}-(0[1-9]|1[0-2])$/

export const RECEIPT_STATUSES = {
  USED: { label: 'Seotud', tone: 'brand' },
  PARTLY_USED: { label: 'Osaliselt seotud', tone: 'warning' },
  PREPAYMENT: { label: 'Ettemaks', tone: 'neutral' }
}

// The columns of the treasurer's sheet "Laekumised"
export const RECEIPT_COLUMNS = [
  { key: 'member', label: 'Liige', sort: 'MEMBER' },
  { key: 'amount', label: 'Summa', sort: 'AMOUNT', isNumber: true },
  { key: 'description', label: 'Mis', sort: 'DESCRIPTION' },
  { key: 'receiptDate', label: 'Kuupäev', sort: 'RECEIPT_DATE' },
  { key: 'running', label: 'Laekunud kokku', isNumber: true },
  { key: 'unused', label: 'Ettemaks', sort: 'UNUSED', isNumber: true },
  { key: 'status', label: 'Staatus' },
  { key: 'source', label: 'Allikas', sort: 'SOURCE' },
  { key: 'transactionType', label: 'Tehinguliik' }
]

// Where the monthly report counts a source
export const REPORT_GROUPS = { SWED_TARTU: 'Swed Tartu', SWED_TALLINN: 'Swed Tallinn', OTHER: 'Muu' }

export function payerName(receipt) {
  return receipt.registerName || receipt.memberName || 'Maksja teadmata'
}

// Query parameters without the empty filters
export function receiptParams(filters) {
  const params = {}
  if (filters.payer === UNKNOWN_PAYER) {
    params.unknownPayerOnly = true
  } else if (filters.payer) {
    params.memberId = filters.payer
  }
  if (YEAR_MONTH.test(filters.month)) {
    params.month = filters.month
  }
  ['status', 'source', 'search'].filter(name => filters[name]).forEach(name => params[name] = filters[name])
  if (filters.sort) {
    params.sort = filters.sort
    params.descending = filters.descending
  }
  return params
}

// receipt = null: a new one
export function receiptFormFor(receipt, today) {
  if (!receipt) {
    return { memberIds: [], isPayerUnknown: false, amount: '', description: '', receiptDate: today, source: '', transactionType: '', note: '' }
  }
  return {
    memberIds: receipt.memberId ? [receipt.memberId] : [],
    isPayerUnknown: !receipt.memberId,
    amount: centsToEuroInput(receipt.amountCents),
    description: receipt.description || '',
    receiptDate: receipt.receiptDate,
    source: receipt.source || '',
    transactionType: receipt.transactionType || '',
    note: receipt.note || '',
    cityId: receipt.cityId
  }
}

// { field, message } of the first mistake, or null
export function findReceiptProblem(form) {
  if (form.memberIds.length === 0 && !form.isPayerUnknown) {
    return { field: 'members', message: 'Vali liige või märgi, et maksja on teadmata.' }
  }
  const amountCents = parseSignedEuroInput(form.amount)
  if (amountCents === null || Math.abs(amountCents) > MAX_AMOUNT_CENTS) {
    return { field: 'amount', message: 'Sisesta summa eurodes, nt 15 või −5,50 (tagasimakse).' }
  }
  if (!isInRange(form.receiptDate)) {
    return { field: 'receiptDate', message: 'Kontrolli kuupäeva.' }
  }
  return null
}

export function receiptRequest(form) {
  return {
    memberId: form.isPayerUnknown ? null : form.memberIds[0],
    amountCents: parseSignedEuroInput(form.amount),
    description: form.description.trim() || null,
    receiptDate: form.receiptDate,
    source: form.source || null,
    transactionType: form.transactionType.trim() || null,
    note: form.note.trim() || null
  }
}

// The next row of the same bank statement: the day and the source stay
export function receiptFormAfterAdding(form) {
  return { ...receiptFormFor(null, form.receiptDate), source: form.source }
}

// The months ("YYYY-MM") in which a duplicate could be
export function monthsToCheck(receiptDate) {
  return [...new Set([-DUPLICATE_DAYS, DUPLICATE_DAYS].map(days => addDaysToDay(receiptDate, days).slice(0, 7)))]
}

// receipts: those of the same payer
export function findDuplicates(receipts, request) {
  const from = addDaysToDay(request.receiptDate, -DUPLICATE_DAYS)
  const until = addDaysToDay(request.receiptDate, DUPLICATE_DAYS)
  return receipts.filter(receipt => receipt.amountCents === request.amountCents && receipt.receiptDate >= from && receipt.receiptDate <= until)
}

// The names to choose from: the active ones and the receipt's own, which may be switched off or come from elsewhere
export function sourceNames(sources, ownSource) {
  const names = sources.filter(source => source.active).map(source => source.name)
  return ownSource && !names.includes(ownSource) ? [...names, ownSource] : names
}
