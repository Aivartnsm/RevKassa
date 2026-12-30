import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // { date, dueDate, settings, alreadyAddedCount, rows }; date "YYYY-MM-DD"
  getDues(date) {
    return axios.get('/api/admin/dues', { params: withAdminCity({ date: date }) })
  },
  // { date, rows: [{ memberId, amountCents }], repeatConfirmed }: all or none
  addDues(request) {
    return axios.post('/api/admin/dues', request, { params: withAdminCity() })
  },
  // { duesCents, clubDuesCents, version }
  updateSettings(settings) {
    return axios.put('/api/admin/dues/settings', settings, { params: withAdminCity() })
  }
}
