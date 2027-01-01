import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  getPayments(status) {
    return axios.get('/api/admin/payments', { params: withAdminCity({ status: status }) })
  },
  // receiptDate: the day the money reached the bank; null = today
  confirmPayment(paymentId, receiptDate) {
    return axios.post('/api/admin/payments/' + paymentId + '/confirm', { receiptDate: receiptDate })
  },
  // note is optional and shown to the member
  rejectPayment(paymentId, note) {
    return axios.post('/api/admin/payments/' + paymentId + '/reject', { note: note })
  },
  // { memberId, amountCents, reference, receiptDate }: entered confirmed at once
  createPayment(payment) {
    return axios.post('/api/admin/payments', payment, { params: withAdminCity() })
  }
}
