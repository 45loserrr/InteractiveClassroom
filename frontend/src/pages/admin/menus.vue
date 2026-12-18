<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { del, get, post, put } from '@/api/http'

const menus = ref([])
const menusLoaded = ref(false)
const editVisible = ref(false)
const editForm = reactive({
  id: '',
  name: '',
  path: '',
  role: 'all',
  sort: 0,
  visible: '1'
})

const editTitle = computed(() => (editForm.id ? '编辑菜单 #' + editForm.id : '新增菜单'))

async function loadMenus() {
  try {
    const res = await get('/api/admin/menus')
    if (res.code !== 200) return
    menus.value = res.data || []
    menusLoaded.value = true
  } catch (error) {
    return
  }
}

function findMenu(id) {
  return menus.value.find((item) => item.id === id) || null
}

function openEdit(id) {
  const m = id === 0 ? null : findMenu(id)
  editForm.id = m ? String(m.id) : ''
  editForm.name = m ? m.name : ''
  editForm.path = m ? m.path : ''
  editForm.role = m ? m.role : 'all'
  editForm.sort = m ? m.sort : 0
  editForm.visible = m ? String(m.visible) : '1'
  editVisible.value = true
}

function closeEdit() {
  editVisible.value = false
}

async function saveMenu() {
  const id = editForm.id
  const name = editForm.name.trim()
  const path = editForm.path.trim()
  if (!name || !path) {
    window.alert('名称和路径都要填')
    return
  }
  const body = {
    name: name,
    path: path,
    role: editForm.role,
    sort: Number(editForm.sort || 0),
    visible: Number(editForm.visible)
  }
  try {
    const res = id
      ? await put('/api/admin/menus/' + id, body)
      : await post('/api/admin/menus', body)
    if (res.code !== 200) return
    closeEdit()
    await loadMenus()
  } catch (error) {
    return
  }
}

async function removeMenu(id) {
  if (!window.confirm('确定删除这个菜单吗？')) return
  try {
    const res = await del('/api/admin/menus/' + id)
    if (res.code === 200) await loadMenus()
  } catch (error) {
    return
  }
}

onMounted(loadMenus)
</script>

<template>
  <div class="container">
    <h1 class="page-title">菜单管理</h1>

    <div class="card">
      <h2>左侧菜单</h2>
      <button class="btn btn-primary" @click="openEdit(0)">新增菜单</button>
      <table class="table" style="margin-top:12px;">
        <thead>
        <tr><th>ID</th><th>名称</th><th>路径</th><th>角色</th><th>排序</th><th>显示</th><th>操作</th></tr>
        </thead>
        <tbody id="menuBody">
          <tr v-for="m in menus" :key="m.id">
            <td>{{ m.id }}</td>
            <td>{{ m.name }}</td>
            <td>{{ m.path }}</td>
            <td>{{ m.role }}</td>
            <td>{{ m.sort }}</td>
            <td>{{ m.visible === 1 ? '显示' : '隐藏' }}</td>
            <td><button class="btn" @click="openEdit(m.id)">编辑</button> <button class="btn" @click="removeMenu(m.id)">删除</button></td>
          </tr>
          <tr v-if="menusLoaded && !menus.length"><td colspan="7" class="muted">暂无菜单</td></tr>
        </tbody>
      </table>
    </div>

    <div class="card" id="editCard" :style="{ display: editVisible ? 'block' : 'none' }">
      <h2 id="editTitle">{{ editTitle }}</h2>
      <input type="hidden" id="editId" v-model="editForm.id">
      <div class="grid">
        <div class="form-row">
          <label>名称</label>
          <input class="input" id="editName" type="text" maxlength="50" v-model="editForm.name">
        </div>
        <div class="form-row">
          <label>路径</label>
          <input class="input" id="editPath" type="text" maxlength="200" placeholder="例如：/admin/users.html" v-model="editForm.path">
        </div>
        <div class="form-row">
          <label>角色</label>
          <select class="input" id="editRole" v-model="editForm.role">
            <option value="all">all（所有人）</option>
            <option value="teacher">teacher（老师）</option>
            <option value="student">student（学生）</option>
          </select>
        </div>
        <div class="form-row">
          <label>排序（小在前）</label>
          <input class="input" id="editSort" type="number" v-model="editForm.sort">
        </div>
        <div class="form-row">
          <label>是否显示</label>
          <select class="input" id="editVisible" v-model="editForm.visible">
            <option value="1">显示</option>
            <option value="0">隐藏</option>
          </select>
        </div>
      </div>
      <button class="btn btn-primary" @click="saveMenu">保存</button> <button class="btn" @click="closeEdit">取消</button>
    </div>
  </div>
</template>
