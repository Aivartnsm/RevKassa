import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  getPayments(status) {
    return axios.get('/api/admin/payments', { params: withAdminCity({ status: status }) })
  },
  confirmPayment(paymentId) {
    return axios.post('/api/admin/payments/' + paymentId + '/confirm')
  },
  // note is optional and shown to the member
  rejectPayment(paymentId, note) {
    return axios.post('/api/admin/payments/' + paymentId + '/reject', { note: note })
  },
  // { memberId, amountCents, reference }: entered confirmed at once
  createPayment(payment) {
    return axios.post('/api/admin/payments', payment, { params: withAdminCity() })
  }
}
