import axios from 'axios'

// Importing the treasurer's sheet, once, and comparing a newer one with the app after it. Only ADMIN
export default {
  // { imported, importedAt, importedBy, memberCount, claimCount, receiptCount, differenceCount }; only imported = false before it
  getImport() {
    return axios.get('/api/admin/import')
  },
  // What the import would do; nothing is saved. Not the sheet or too big: 175, already imported: 178
  preview(file) {
    const data = new FormData()
    data.append('file', file, 'tabel.xlsx')
    return axios.post('/api/admin/import/preview', data)
  },
  // request: { fileHash, members: [{ registerName, cityId, memberId }] }, only the people whose city or account was changed → as getImport (201)
  importSheet(file, request) {
    const data = new FormData()
    data.append('file', file, 'tabel.xlsx')
    data.append('request', new Blob([JSON.stringify(request)], { type: 'application/json' }))
    return axios.post('/api/admin/import', data)
  },
  // The 50 newest: [{ checkedAt, checkedBy, differenceCount, onlyInSheetCount, ... }]
  getChecks() {
    return axios.get('/api/admin/import/checks')
  },
  // Nothing but the numbers is saved → { fileHash, summary, canTakeOver, problems, onlyInSheet, onlyInApp, changed, ... } (201)
  check(file) {
    const data = new FormData()
    data.append('file', file, 'tabel.xlsx')
    return axios.post('/api/admin/import/checks', data)
  },
  // request: { fileHash, rows: [{ kind, row, id, version, cityId }] }; row alone = add, id alone = delete, both = change → as check
  takeOver(file, request) {
    const data = new FormData()
    data.append('file', file, 'tabel.xlsx')
    data.append('request', new Blob([JSON.stringify(request)], { type: 'application/json' }))
    return axios.post('/api/admin/import/take-over', data)
  },
  // Cannot be undone → as getImport
  endParallelUse() {
    return axios.post('/api/admin/import/end-parallel-use')
  },
  // month: "2026-12" → [{ memberId, memberName, registerName, month, amountCents }]
  getBarMonths(month) {
    return axios.get('/api/admin/import/bar-months', { params: { month: month } })
  }
}
