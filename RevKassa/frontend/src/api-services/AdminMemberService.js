import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // All members by name, active and inactive; balanceCents is the one in the chosen city
  getMembers() {
    return axios.get('/api/admin/members', { params: withAdminCity() })
  },
  // → { member, pin }: the PIN is shown this one time only; the invite email goes out at once
  createMember(member) {
    return axios.post('/api/admin/members', member)
  },
  // Same fields plus active and the loaded version (409 if someone saved in between)
  updateMember(memberId, member) {
    return axios.put('/api/admin/members/' + memberId, member, { params: withAdminCity() })
  },
  // All the roles the member has from now on ([] = none) → the member with roles: [{ roleId, name }]. Only ADMIN
  updateRoles(memberId, roleIds) {
    return axios.put('/api/admin/members/' + memberId + '/roles', { roleIds: roleIds }, { params: withAdminCity() })
  },
  sendInvite(memberId) {
    return axios.post('/api/admin/members/' + memberId + '/invite')
  },
  // → { pin }, shown once
  resetPin(memberId) {
    return axios.post('/api/admin/members/' + memberId + '/pin')
  },
  // { amountCents (signed), note }
  addAdjustment(memberId, adjustment) {
    return axios.post('/api/admin/members/' + memberId + '/adjustments', adjustment, { params: withAdminCity() })
  },
  // The chosen city's: { purchases, page, hasMore }, newest first, 20 per page
  getPurchases(memberId, page) {
    return axios.get('/api/admin/members/' + memberId + '/purchases', { params: withAdminCity({ page: page }) })
  }
}
