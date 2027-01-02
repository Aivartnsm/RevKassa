import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // Every level: [{ levelId, name, active, allowed }]
  getLevels() {
    return axios.get('/api/admin/valve/levels', { params: withAdminCity() })
  },
  // levelIds: the levels whose members may keep watch; answers like getLevels
  saveLevels(levelIds) {
    return axios.put('/api/admin/valve/levels', { levelIds: levelIds }, { params: withAdminCity() })
  },
  // { reports, page, hasNext }, newest first, 30 per page
  getReports(page = 0) {
    return axios.get('/api/admin/valve/reports', { params: withAdminCity({ page: page }) })
  },
  // { report, lines: [{ productId, name, expectedQty, countedQty, difference }] }, as it was that day
  getReport(reportId) {
    return axios.get('/api/admin/valve/reports/' + reportId)
  }
}
