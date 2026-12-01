import axios from 'axios'

export default {
  // Every level: [{ levelId, name, active, allowed }]
  getLevels() {
    return axios.get('/api/admin/valve/levels')
  },
  // levelIds: the levels whose members may keep watch; answers like getLevels
  saveLevels(levelIds) {
    return axios.put('/api/admin/valve/levels', { levelIds: levelIds })
  },
  // { reports, page, hasNext }, newest first, 30 per page
  getReports(page = 0) {
    return axios.get('/api/admin/valve/reports', { params: { page: page } })
  }
}
