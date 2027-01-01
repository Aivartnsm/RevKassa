import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // { receipts, page, hasNext } of the chosen city, 50 per page; filters: see receiptParams in utils/receipts.js
  getReceipts(params, page) {
    return axios.get('/api/admin/receipts', { params: withAdminCity({ ...params, page: page }) })
  },
  // { memberId (null = unknown payer), amountCents, description, receiptDate, source, transactionType, note }
  addReceipt(receipt) {
    return axios.post('/api/admin/receipts', { receipts: [receipt] }, { params: withAdminCity() })
  },
  // The same fields plus cityId and the loaded version (409 if someone saved in between)
  updateReceipt(receiptId, receipt) {
    return axios.put('/api/admin/receipts/' + receiptId, receipt)
  },
  deleteReceipt(receiptId, version) {
    return axios.delete('/api/admin/receipts/' + receiptId, { params: { version: version } })
  },
  // Shared by all cities: [{ sourceId, name, reportGroup, active }]
  getSources() {
    return axios.get('/api/admin/receipt-sources')
  },
  createSource(source) {
    return axios.post('/api/admin/receipt-sources', source)
  },
  // { name, reportGroup, active }; a used source cannot be renamed (172)
  updateSource(sourceId, source) {
    return axios.put('/api/admin/receipt-sources/' + sourceId, source)
  }
}
