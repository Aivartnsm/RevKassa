import { createRouter, createWebHistory } from 'vue-router'
import LoginView from '@/views/LoginView.vue'

// F03 adds the member and admin routes and their guards
const routes = [
  { path: '/', name: 'login', component: LoginView }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

export default router
