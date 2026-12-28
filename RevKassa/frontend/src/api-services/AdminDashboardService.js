import axios from 'axios'
import { withAdminCity } from '@/utils/adminCity'

export default {
  // Open debts, payments to confirm, stock to check, largest debts, top products this month, upcoming events
  getDashboard() {
    return axios.get('/api/admin/dashboard', { params: withAdminCity() })
  }
}
