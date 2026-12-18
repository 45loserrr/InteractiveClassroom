import { createRouter, createWebHashHistory } from 'vue-router'
import AppLayout from '@/layout/AppLayout.vue'
import Login from '@/views/Login.vue'
import Missing from '@/views/Missing.vue'
import { getToken } from '@/utils/auth'

const pageModules = import.meta.glob('../pages/**/*.vue')

const pageTitles = {
  '/teacher/home': '建课 - 移动互动课堂',
  '/teacher/members': '课堂成员 - 移动互动课堂',
  '/teacher/attendance': '课堂考勤 - 移动互动课堂',
  '/teacher/publish': '发题与题库 - 移动互动课堂',
  '/teacher/homework': '作业发布与批改 - 移动互动课堂',
  '/teacher/competition': '竞赛组队 - 移动互动课堂',
  '/teacher/dashboard': '教学总览 - 移动互动课堂',
  '/teacher/mood': '课堂心情反馈 - 移动互动课堂',
  '/student/batch': '答题批次与批改 - 移动互动课堂',
  '/screen/index': '课堂大屏',
  '/report/index': '数据导出 - 移动互动课堂',
  '/report/grades': '成绩分析与公示',
  '/report/import': '导入导出中心',
  '/report/custom': '自定义报表',
  '/files': '课件与附件 - 移动互动课堂',
  '/message': '消息与待办 - 移动互动课堂',
  '/profile': '个人中心 - 移动互动课堂',
  '/admin/users': '用户管理 - 移动互动课堂',
  '/admin/menus': '菜单管理 - 移动互动课堂'
}

function toRoutePath(file) {
  return '/' + file.replace(/^\.\.\/pages\//, '').replace(/\.vue$/, '')
}

const pageRoutes = Object.keys(pageModules)
  .sort()
  .map((file) => {
    const path = toRoutePath(file)
    return {
      path,
      component: pageModules[file],
      meta: {
        title: pageTitles[path] || '移动互动课堂',
        bare: path.indexOf('/screen/') === 0
      }
    }
  })

const routes = [
  {
    path: '/login',
    name: 'login',
    component: Login,
    meta: { title: '登录 - 移动互动课堂' }
  },
  {
    path: '/',
    component: AppLayout,
    meta: { requiresAuth: true },
    children: [
      {
        path: '',
        redirect: () => (getToken() ? '/teacher/home' : '/login')
      },
      ...pageRoutes,
      {
        path: '/:pathMatch(.*)*',
        name: 'missing',
        component: Missing,
        meta: { title: '页面不存在 - 移动互动课堂' }
      }
    ]
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

router.beforeEach((to) => {
  if (to.matched.some((record) => record.meta.requiresAuth) && !getToken()) {
    return { path: '/login', replace: true }
  }
  return true
})

router.afterEach((to) => {
  document.title = to.meta.title || '移动互动课堂'
})

export default router
