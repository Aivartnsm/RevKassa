import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // { memberCount, debtorCount, openClaimCount, debtCents, overdueCents, formerDebtorCount, formerDebtCents, ibans, members }
  // of the chosen city; owedCents: positive = debt, negative = prepaid
  getDebts() {
    return axios.get('/api/admin/debts', { params: withAdminCity() })
  },
  // { member, claims, barMonths }; 404 when the member has nothing to do with the city
  getMemberDebt(memberId) {
    return axios.get('/api/admin/debts/' + memberId, { params: withAdminCity() })
  },
  // { agreement, comment, version }: both texts at once, the same in every city (409 if someone saved in between)
  updateComment(memberId, comment) {
    return axios.put('/api/admin/debts/' + memberId + '/comment', comment, { params: withAdminCity() })
  }
}
