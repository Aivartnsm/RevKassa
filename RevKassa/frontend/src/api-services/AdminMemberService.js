import axios from 'axios'

export default {
  // All members by name, active and inactive
  getMembers() {
    return axios.get('/api/admin/members')
  },
  // → { member, pin }: the PIN is shown this one time only; the invite email goes out at once
  createMember(member) {
    return axios.post('/api/admin/members', member)
  },
  // Same fields plus active and the loaded version (409 if someone saved in between)
  updateMember(memberId, member) {
    return axios.put('/api/admin/members/' + memberId, member)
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
    return axios.post('/api/admin/members/' + memberId + '/adjustments', adjustment)
  },
  // { purchases, page, hasMore }, newest first, 20 per page
  getPurchases(memberId, page) {
    return axios.get('/api/admin/members/' + memberId + '/purchases', { params: { page: page } })
  }
}
