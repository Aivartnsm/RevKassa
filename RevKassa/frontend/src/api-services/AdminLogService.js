import axios from 'axios'

export default {
  // { entries, page, hasNext }, newest first, 50 per page.
  // filters: { from, to ("YYYY-MM-DD", both days included), cityId, actorId, category, search }; empty ones are
  // left out (no cityId = every city, with logins and other rows that have no city)
  getLogs(filters, page = 0) {
    const params = { page: page }
    Object.entries(filters).forEach(([key, value]) => {
      if (value !== null && value !== '') {
        params[key] = value
      }
    })
    return axios.get('/api/admin/logs', { params: params })
  }
}
