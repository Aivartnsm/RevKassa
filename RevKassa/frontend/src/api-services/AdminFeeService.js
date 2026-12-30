import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

// The monthly fees the app charged by itself before the treasurer's own list (AdminDuesService)
export default {
  // One month's charges with totals and the list of months; month "YYYY-MM", null = the newest one
  getCharges(month) {
    return axios.get('/api/admin/fees/charges', { params: withAdminCity({ month: month }) })
  },
  // The note is required and shown to the member
  waiveCharge(chargeId, note) {
    return axios.post('/api/admin/fees/charges/' + chargeId + '/waive', { note: note })
  }
}
