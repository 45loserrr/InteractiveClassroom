window.M1Ui = (() => {
  function url(path, parameters = {}) {
    const query = new URLSearchParams();
    for (const [key, value] of Object.entries(parameters)) {
      if (value !== '' && value != null) query.set(key, value);
    }
    return query.size ? path + '?' + query : path;
  }

  async function classrooms(select, user) {
    const result = await myFetch(url('/api/classroom/list', { teacherId: user.userId }));
    if (result.code !== 200) return false;
    for (const item of result.data) select.add(new Option(item.name, item.id));
    const saved = localStorage.getItem('classroomId');
    if (Array.from(select.options).some(item => item.value === saved)) select.value = saved;
    if (!select.value && result.data.length) select.value = result.data[0].id;
    if (!result.data.length) select.options[0].text = '暂无课堂，请先建课';
    return true;
  }

  async function busy(button, action) {
    if (button.disabled) return;
    button.disabled = true;
    try {
      return await action();
    } finally {
      button.disabled = false;
    }
  }

  function notice(element, text, error = false) {
    element.textContent = text;
    element.classList.toggle('notice-error', error);
    element.hidden = !text;
  }

  function renderRows(body, rows, columns, render) {
    body.innerHTML = rows.length ? rows.map(render).join('') :
      '<tr><td class="m1-empty" colspan="' + columns + '">暂无数据</td></tr>';
  }

  function pager(data) {
    const lastPage = Math.max(1, Math.ceil(data.total / data.pageSize));
    document.getElementById('previousPage').disabled = data.page <= 1;
    document.getElementById('nextPage').disabled = data.page >= lastPage;
    document.getElementById('pageInfo').textContent = '第 ' + data.page + ' / ' + lastPage + ' 页，共 ' + data.total + ' 条';
  }

  async function allRows(path, filters) {
    const rows = [];
    for (let page = 1; ; page++) {
      const result = await myFetch(url(path, { ...filters, page, pageSize: 100 }));
      if (result.code !== 200) return null;
      rows.push(...result.data.rows);
      if (!result.data.rows.length || rows.length >= result.data.total) return rows;
    }
  }

  function save(blob, name) {
    const link = document.createElement('a');
    link.href = URL.createObjectURL(blob);
    link.download = name;
    link.click();
    setTimeout(() => URL.revokeObjectURL(link.href), 1000);
  }

  function csvCell(value) {
    let text = String(value ?? '');
    if (typeof value !== 'number' && /^[\s]*[=+\-@\t\r]/.test(text)) text = "'" + text;
    return '"' + text.replace(/"/g, '""') + '"';
  }

  function csv(filename, headings, rows) {
    const text = [headings, ...rows].map(row => row.map(csvCell).join(',')).join('\r\n');
    save(new Blob(['\uFEFF', text], { type: 'text/csv;charset=utf-8' }), filename);
  }

  function table(headings, rows) {
    return '<table class="table"><thead><tr>' +
      headings.map(value => '<th scope="col">' + escapeHtml(value) + '</th>').join('') +
      '</tr></thead><tbody>' +
      rows.map(row => '<tr>' + row.map(value => '<td>' + escapeHtml(value) + '</td>').join('') + '</tr>').join('') +
      '</tbody></table>';
  }

  function print(title, content) {
    document.getElementById('m1Print').innerHTML = '<h1>' + escapeHtml(title) + '</h1>' + content;
    window.print();
  }

  // common.js 的 myFetch 用于 JSON。上传和下载共用以下二进制请求入口。
  async function transfer(path, method, body, filename) {
    try {
      const response = await fetch(path, { method, body, headers: { token: getLoginUser().token } });
      const contentType = response.headers.get('Content-Type') || '';
      if (filename && response.ok && contentType.startsWith('application/octet-stream')) {
        save(await response.blob(), filename);
        return { code: 200 };
      }
      const result = contentType.includes('application/json') ? await response.json() : {};
      const code = result.code || response.status;
      if (code === 401) logout();
      const msg = code === 413 ? '文件超过服务端允许的大小' :
        (result.msg || result.message || '传输失败，请重试');
      return { ...result, code, msg };
    } catch {
      return { code: 500, msg: '网络连接失败，请重试' };
    }
  }

  return { url, classrooms, busy, notice, renderRows, pager, allRows, csv, table, print, transfer };
})();
