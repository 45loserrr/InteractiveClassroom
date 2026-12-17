(() => {
  const user = checkLogin('teacher');
  if (!user) return;
  fillUser();

  const byId = id => document.getElementById(id);
  const filtersForm = byId('memberFilters');
  const classroom = byId('classroomId');
  const body = byId('membersBody');
  const editor = byId('memberEditor');
  const editorForm = byId('memberForm');
  const status = byId('memberNotice');
  const roles = { student: '学生', assistant: '助教', audit: '旁听' };
  const sources = { manual: '手工添加', import: 'CSV 导入', code: '口令入课', roster: '名单导入' };
  const headings = ['学号', '姓名', '课堂昵称', '账号', '绑定状态', '角色', '来源', '加入时间', '课堂活动'];
  let currentPage = 1;
  let requestVersion = 0;
  let pageMembers = [];
  let importErrors = [];
  let editingId = null;

  function filters() {
    return Object.fromEntries(new FormData(filtersForm));
  }

  function cells(row) {
    return [row.studentNo, row.studentName, row.nickname, row.username, row.userId ? '已绑定' : '待绑定',
      roles[row.role] || row.role, sources[row.source] || row.source, row.joinTime, row.active ? '有记录' : '暂无'];
  }

  function renderMember(row) {
    const account = (row.username || '—') + (row.userId ? '（已绑定）' : '（待绑定）');
    const shown = [row.studentNo, row.studentName, row.nickname, account,
      roles[row.role] || row.role, sources[row.source] || row.source, row.joinTime];
    const actions = ['详情', '编辑', '移出'].map(label =>
      '<button class="btn" data-action="' + label + '" data-id="' + row.id + '">' + label + '</button>').join('');
    return '<tr>' + shown.map(value => '<td>' + escapeHtml(value || '—') + '</td>').join('') +
      '<td>' + actions + '</td></tr>';
  }

  function displayStats(summary) {
    const percent = count => summary.total ? (100 * count / summary.total).toFixed(1) + '%' : '0%';
    const metrics = [
      ['成员总数', summary.total], ['账号绑定率', percent(summary.bound), summary.bound],
      ['互动活跃率', percent(summary.active), summary.active], ['手工添加', summary.manual, summary.manual],
      ['CSV 导入', summary.imported, summary.imported], ['口令入课', summary.code, summary.code]
    ];
    byId('memberMetrics').innerHTML = metrics.map(([label, value, count]) => {
      const bar = count == null ? '' : '<progress aria-label="' + label + '" title="' + count + ' / ' +
        summary.total + '" max="' + Math.max(summary.total, 1) + '" value="' + count + '"></progress>';
      return '<div><dt>' + label + '</dt><dd>' + value + bar + '</dd></div>';
    }).join('');
  }

  async function reload(page = 1) {
    if (!classroom.value) return;
    const version = ++requestVersion;
    const [result, summary] = await Promise.all([
      myFetch(M1Ui.url('/api/member/list', { ...filters(), page })),
      myFetch(M1Ui.url('/api/member/summary', { classroomId: classroom.value }))
    ]);
    if (version !== requestVersion) return;
    if (summary.code === 200) displayStats(summary.data);
    if (result.code !== 200) return;
    currentPage = result.data.page;
    pageMembers = result.data.rows;
    M1Ui.renderRows(body, pageMembers, 8, renderMember);
    M1Ui.pager(result.data);
  }

  function openEditor(row) {
    editingId = row?.id ?? null;
    editorForm.reset();
    byId('memberEditorTitle').textContent = row ? '编辑课堂成员' : '添加成员';
    byId('memberIdentity').hidden = !!row;
    byId('editStudentNo').disabled = !!row;
    byId('editName').disabled = !!row;
    byId('editNickname').value = row?.nickname || '';
    byId('editRole').value = row?.role || 'student';
    editor.showModal();
  }

  filtersForm.addEventListener('submit', event => {
    event.preventDefault();
    reload();
  });
  classroom.addEventListener('change', () => {
    importErrors = [];
    byId('downloadImportErrors').hidden = true;
    M1Ui.notice(status, '');
    reload();
  });
  byId('previousPage').addEventListener('click', () => reload(currentPage - 1));
  byId('nextPage').addEventListener('click', () => reload(currentPage + 1));
  byId('addMember').addEventListener('click', () => {
    if (!classroom.value) return M1Ui.notice(status, '请先选择课堂', true);
    openEditor();
  });
  byId('cancelMemberEdit').addEventListener('click', () => editor.close());

  editorForm.addEventListener('submit', event => {
    event.preventDefault();
    M1Ui.busy(event.submitter, async () => {
      const payload = { ...Object.fromEntries(new FormData(editorForm)), classroomId: Number(classroom.value) };
      const result = await myFetch(editingId ? '/api/member/' + editingId : '/api/member',
        editingId ? 'PUT' : 'POST', payload);
      if (result.code === 200) {
        editor.close();
        M1Ui.notice(status, result.msg);
        await reload();
      }
    });
  });

  body.addEventListener('click', event => {
    const button = event.target.closest('button[data-id]');
    if (!button) return;
    const row = pageMembers.find(item => item.id === Number(button.dataset.id));
    if (!row) return;
    if (button.dataset.action === '编辑') return openEditor(row);
    const endpoint = M1Ui.url('/api/member/' + row.id, { classroomId: classroom.value });
    M1Ui.busy(button, async () => {
      if (button.dataset.action === '移出') {
        if (!confirm('移出这位成员？历史签到和答题记录会保留。')) return;
        const result = await myFetch(endpoint, 'DELETE');
        if (result.code === 200) {
          M1Ui.notice(status, result.msg);
          await reload();
        }
        return;
      }
      const result = await myFetch(endpoint);
      if (result.code !== 200) return;
      const { member, activity } = result.data;
      const detail = headings.map((heading, index) => [heading, cells(member)[index]]);
      detail.push(['历史签到', activity.checkins], ['答题次数', activity.answers], ['答对次数', activity.correctAnswers]);
      byId('memberDetailsContent').innerHTML = M1Ui.table(['项目', '记录'], detail);
      byId('memberDetails').showModal();
    });
  });

  byId('downloadTemplate').addEventListener('click', () =>
    M1Ui.csv('课堂成员模板.csv', ['学号', '姓名', '账号', '角色', '课堂昵称'], []));
  byId('downloadImportErrors').addEventListener('click', () =>
    M1Ui.csv('课堂成员导入错误.csv', ['记录行', '学号', '原因'], importErrors.map(row => [row.row, row.studentNo, row.reason])));

  byId('importMembers').addEventListener('submit', event => {
    event.preventDefault();
    if (!classroom.value) return M1Ui.notice(status, '请先选择课堂', true);
    if (!confirm('导入该课堂的名单？重复条目会列入错误清单。')) return;
    M1Ui.busy(event.submitter, async () => {
      const targetClassroom = classroom.value;
      const result = await M1Ui.transfer(M1Ui.url('/api/member/import', { classroomId: targetClassroom }),
        'POST', new FormData(event.target));
      if (targetClassroom !== classroom.value) return;
      if (result.code !== 200) return M1Ui.notice(status, result.msg, true);
      const report = result.data;
      importErrors = report.errors;
      byId('downloadImportErrors').hidden = !importErrors.length;
      M1Ui.notice(status, '共 ' + report.total + ' 条，添加 ' + report.inserted + ' 条，跳过 ' + report.skipped + ' 条。');
      event.target.reset();
      await reload();
    });
  });

  for (const [id, mode] of [['exportMembers', 'csv'], ['printRoster', 'roster'], ['printSeats', 'seats']]) {
    byId(id).addEventListener('click', event => {
      if (!classroom.value) return M1Ui.notice(status, '请先选择课堂', true);
      const classroomName = classroom.selectedOptions[0].text;
      M1Ui.busy(event.currentTarget, async () => {
        const rows = await M1Ui.allRows('/api/member/list', filters());
        if (!rows) return;
        if (mode === 'csv') return M1Ui.csv('课堂成员.csv', headings, rows.map(cells));
        if (mode === 'roster') return M1Ui.print(classroomName + '花名册', M1Ui.table(headings, rows.map(cells)));
        const seats = rows.map((row, index) => '<div>' + (index + 1) + ' 号<br>' +
          escapeHtml(row.studentName) + '<br>' + escapeHtml(row.studentNo || '—') + '</div>').join('');
        M1Ui.print(classroomName + '座次表', seats ? '<div class="m1-seats">' + seats + '</div>' : '<p>暂无数据</p>');
      });
    });
  }
  M1Ui.classrooms(classroom, user).then(ready => { if (ready) reload(); });
})();
