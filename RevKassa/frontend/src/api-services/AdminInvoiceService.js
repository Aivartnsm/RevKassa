import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // Members in debt, largest debt first, with defaultSelected
  getCandidates() {
    return axios.get('/api/admin/invoices/candidates', { params: withAdminCity() })
  },
  // The email a member would get now: { number, amountCents, dueDate, to, subject, body }
  getPreview(memberId) {
    return axios.get('/api/admin/invoices/preview', { params: withAdminCity({ memberId: memberId }) })
  },
  // One result per member: SENT, FAILED (with the invoice and its error) or SKIPPED
  sendInvoices(memberIds) {
    return axios.post('/api/admin/invoices', { memberIds: memberIds }, { params: withAdminCity() })
  },
  // Newest first, 20 per page; memberId optional
  getInvoices(page, memberId = null) {
    const params = withAdminCity({ page: page })
    if (memberId !== null) {
      params.memberId = memberId
    }
    return axios.get('/api/admin/invoices', { params: params })
  },
  // A FAILED invoice again, same number
  resendInvoice(invoiceId) {
    return axios.post('/api/admin/invoices/' + invoiceId + '/resend')
  }
}
