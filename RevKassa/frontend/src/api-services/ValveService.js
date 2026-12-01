import axios from 'axios'

export default {
  // { products: [{ productId, name, style, stockQty }], cashBalanceCents, recentReports }
  getValve() {
    return axios.get('/api/valve')
  },
  // { note, stockLines: [{ productId, countedQty }], cashCountedCents } → the valve page again (201).
  // A product counted twice 125, not allowed 161
  createReport(report) {
    return axios.post('/api/valve/reports', report)
  },
  // The valve page is open: a PIN session lasts 30 min (204)
  startWatch() {
    return axios.post('/api/valve/session')
  },
  // Leaving the valve page: a PIN session is back to 1 min (204)
  endWatch() {
    return axios.delete('/api/valve/session')
  }
}
