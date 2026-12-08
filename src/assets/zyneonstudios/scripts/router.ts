import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import Library from "@/pages/Library.vue";
import DashboardSearch from "@/components/DashboardSearch.vue";
import Dashboard from "@/pages/Dashboard.vue";
import NotFound from "@/pages/errors/NotFound.vue";
import Settings from "@/pages/Settings.vue";
import Discover from "@/pages/Discover.vue";
import Index from "@/pages/Index.vue";
import Downloads from "@/pages/Downloads.vue";
import ExternalLink from "@/pages/ExternalLink.vue";

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
  }
}

declare global {
  interface Window { getUrl?: (url: string) => void }
}

const routes: RouteRecordRaw[] = [
  { path: '/downloads', name: 'Downloads', meta: { title: 'Downloads' }, component: Downloads },
  { path: '/601', name: 'ExternalLink', meta: { title: 'External link' }, component: ExternalLink },
  {
    path: '/',
    alias: ['/index', '/index.html'],
    name: 'Index',
    meta: { title: 'Start' },
    component: Index
  },
  {
    path: '/dashboard',
    name: 'Dashboard',
    meta: { title: 'Dashboard' },
    component: Dashboard
  },
  {
    path: '/discover',
    name: 'Discover',
    meta: { title: 'Discover' },
    component: Discover
  },
  {
    path: '/search',
    name: 'Search',
    meta: { title: 'Search' },
    component: DashboardSearch
  },
  {
    path: '/library',
    name: 'Library',
    meta: { title: 'Library' },
    component: Library
  },
  {
    path: '/settings',
    name: 'Settings',
    meta: { title: 'Settings' },
    component: Settings
  },
  {
    path: '/:pathMatch(.*)*',
    name: 'Error: 404',
    meta: { title: 'Not found' },
    component: NotFound
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.afterEach((to) => {
  const defaultTitle = 'NEX App'
  document.title = to.meta.title ? `${defaultTitle} » ${to.meta.title}` : defaultTitle
  window.getUrl?.(window.location.href)
})

export default router
