
// ---------- 1. 退出登录 ----------
window.logout = function () {
  var token = localStorage.getItem('token');
  // 告诉后端移除会话（失败也没关系，本地照样清）
  if (token) {
    try {
      fetch('/api/auth/logout', { method: 'POST', headers: { 'token': token } });
    } catch (e) { /* 忽略 */ }
  }
  localStorage.removeItem('token');
  localStorage.removeItem('role');
  localStorage.removeItem('realName');
  localStorage.removeItem('userId');
  localStorage.removeItem('classroomId');
  localStorage.removeItem('classroomCode');
  localStorage.removeItem('classroomName');
  location.replace('/index.html');
};

// ---------- 2. 请求封装 ----------
// 用法：
//   const res = await myFetch('/api/classroom/list', 'GET');
//   const res = await myFetch('/api/checkin', 'POST', { classroomId: 1 });
// 返回：{ code, msg, data }
window.myFetch = async function (url, method, data) {
  method = method || 'GET';

  var headers = { 'Content-Type': 'application/json' };
  var token = localStorage.getItem('token');
  if (token) {
    headers['token'] = token;
  }

  var options = { method: method, headers: headers };
  // GET 请求参数请直接拼在 url 后面，这里只给 POST/PUT 加 body
  if (data && method !== 'GET') {
    options.body = JSON.stringify(data);
  }

  try {
    var response = await fetch(url, options);
    var result = await response.json();

    if (result.code !== 200) {
      alert(result.msg || '请求失败');

      // token 没了或没登录：清空后回登录页
      if (result.code === 401) {
        logout();
      }
    }

    return result;
  } catch (e) {
    alert('网络出错了：' + e);
    return { code: 500, msg: '网络出错', data: null };
  }
};

// ---------- 3. 当前登录用户 ----------
window.getLoginUser = function () {
  return {
    token: localStorage.getItem('token') || '',
    role: localStorage.getItem('role') || '',
    realName: localStorage.getItem('realName') || '',
    userId: Number(localStorage.getItem('userId') || 0)
  };
};

// ---------- 4. 登录校验 ----------
// 用法：
//   var user = checkLogin();            // 只要登录就行
//   var user = checkLogin('teacher');   // 必须是老师
// 返回 null 表示没登录 / 角色不对，页面已经自动跳走了
window.checkLogin = function (needRole) {
  var user = getLoginUser();

  if (!user.token) {
    location.replace('/index.html');
    return null;
  }

  if (needRole && user.role !== needRole) {
    alert('这个页面不是给你用的');
    location.replace(user.role === 'teacher' ? '/teacher/' : '/student/');
    return null;
  }

  return user;
};

// ---------- 5. 把用户名显示到导航栏 ----------
window.fillUser = function () {
  var el = document.getElementById('userName');
  if (el) {
    var user = getLoginUser();
    el.innerText = user.realName || user.role || '未登录';
  }
  renderMenu();
};

// ---------- 6. 左侧菜单（按角色从后端取） ----------
// 页面导航栏里的 <div class="links"> 会被后端菜单替换；
// 如果接口失败，保留页面里写死的链接作为兜底。
window.renderMenu = async function () {
  var box = document.querySelector('.links');
  if (!box) {
    return;
  }
  var token = localStorage.getItem('token');
  if (!token) {
    return;
  }
  try {
    var response = await fetch('/api/menu/tree', { headers: { 'token': token } });
    var result = await response.json();
    if (result.code !== 200 || !Array.isArray(result.data)) {
      return;
    }
    var current = location.pathname;
    // 保留原来的“用户名”和“退出”两个元素，把中间换成后端菜单
    var keep = [];
    for (var k = 0; k < box.children.length; k++) {
      var node = box.children[k];
      if (node.id === 'userName' || (node.tagName === 'A' && (node.getAttribute('href') || '').indexOf('logout') >= 0)) {
        keep.push(node);
      }
    }
    var html = '';
    for (var i = 0; i < result.data.length; i++) {
      var item = result.data[i];
      var href = item.path;
      // 大屏入口自动带上当前课堂 id，避免打开后停在上节课
      if (href.indexOf('/screen/') === 0) {
        var cid = localStorage.getItem('classroomId');
        if (cid) {
          href += '?classroomId=' + cid;
        }
      }
      var active = current === item.path || current.indexOf(item.path) === 0 ? ' active' : '';
      html += '<a href="' + href + '" class="menu-item' + active + '">' + escapeHtml(item.name) + '</a>';
    }
    box.innerHTML = html;
    for (var j = 0; j < keep.length; j++) {
      box.appendChild(keep[j]);
    }
  } catch (e) {
    // 网络错误用页面里的静态菜单
  }
};

// ---------- 7. HTML 转义 ----------
window.escapeHtml = function (s) {
  return String(s == null ? '' : s)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#39;');
};
