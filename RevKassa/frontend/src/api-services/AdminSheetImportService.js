import axios from 'axios'

// Importing the treasurer's sheet, once. Only ADMIN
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
  }
}
