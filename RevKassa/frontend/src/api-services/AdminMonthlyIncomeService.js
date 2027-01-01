import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // { month, source, months, totals, barCashCents, claimNames, recentMonths, sources, claims } of the chosen city;
  // params: see incomeParams in utils/monthlyIncome.js
  getMonthlyIncome(params) {
    return axios.get('/api/admin/monthly-income', { params: withAdminCity(params) })
  }
}
