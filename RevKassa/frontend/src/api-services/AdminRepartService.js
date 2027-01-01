import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // Who takes part in the chosen city and how much; nothing is saved. { batchId, date, dueDate, withoutResidenceCount, rows }
  getPreview(amountCents, description, date) {
    return axios.get('/api/admin/reparts/preview', { params: withAdminCity({ amountCents: amountCents, description: description, date: date }) })
  },
  // { batchId, date, rows: [{ memberId, amountCents, description }] }: all or none; the same batchId again: 182
  addRepart(request) {
    return axios.post('/api/admin/reparts', request, { params: withAdminCity() })
  },
  // The whole repart → { deletedCount, totalCents }
  deleteRepart(batchId) {
    return axios.delete('/api/admin/reparts/' + batchId, { params: withAdminCity() })
  }
}
