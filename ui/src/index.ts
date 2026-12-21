import { definePlugin } from '@halo-dev/ui-shared'
import { markRaw } from 'vue'
import NavMenuIcon from './views/NavMenuIcon.vue'
import './styles/console.css'

export default definePlugin({
  components: {},
  routes: [
    {
      parentName: 'Root',
      route: {
        path: '/nav',
        name: 'NavAdmin',
        component: () => import('./views/NavAdminView.vue'),
        meta: {
          title: '网址导航',
          permissions: ['plugin:plugin-nav:manage'],
          searchable: true,
          menu: {
            name: '网址导航',
            group: 'tool',
            icon: markRaw(NavMenuIcon),
            priority: 10,
          },
        },
      },
    },
  ],
  extensionPoints: {},
})
