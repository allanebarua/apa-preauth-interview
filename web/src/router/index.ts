import { createRouter, createWebHistory } from 'vue-router'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    { path: '/', redirect: { name: 'preauth-list' } },
    {
      path: '/preauth',
      name: 'preauth-list',
      component: () => import('@/views/PreauthListView.vue'),
    },
    {
      path: '/preauth/new',
      name: 'preauth-new',
      component: () => import('@/views/PreauthCreateView.vue'),
    },
    {
      path: '/preauth/:id(\\d+)',
      name: 'preauth-detail',
      component: () => import('@/views/PreauthDetailView.vue'),
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
    },
  ],
})

export default router
