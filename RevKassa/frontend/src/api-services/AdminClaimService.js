import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // { claims, page, hasNext } of the chosen city, 50 per page; filters: see claimParams in utils/claims.js
  getClaims(params, page) {
    return axios.get('/api/admin/claims', { params: withAdminCity({ ...params, page: page }) })
  },
  // One or more claims, all or none: [{ memberId, amountCents, description, claimDate, dueDate, source, transactionType, note }]
  addClaims(claims) {
    return axios.post('/api/admin/claims', { claims: claims }, { params: withAdminCity() })
  },
  // The same fields plus cityId and the loaded version (409 if someone saved in between)
  updateClaim(claimId, claim) {
    return axios.put('/api/admin/claims/' + claimId, claim)
  },
  deleteClaim(claimId, version) {
    return axios.delete('/api/admin/claims/' + claimId, { params: { version: version } })
  }
}
