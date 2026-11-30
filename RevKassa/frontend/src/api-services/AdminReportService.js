import axios from 'axios'

export default {
  // from and to as "YYYY-MM-DD" (both days included, club time); left out = no limit on that side
  getSalesReport(from, to) {
    const params = {}
    if (from) {
      params.from = from
    }
    if (to) {
      params.to = to
    }
    return axios.get('/api/admin/reports/sales', { params: params })
  }
}
