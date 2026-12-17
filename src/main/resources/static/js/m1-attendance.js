(() => {
  const user = checkLogin('teacher');
  if (!user) return;
  fillUser();

  const byId = id => document.getElementById(id);
  const filtersForm = byId('attendanceFilters');
  const classroom = byId('attendanceClassroom');
  const batchSelect = byId('attendanceBatch');
  const batchForm = byId('batchForm');
  const batchEditor = byId('batchEditor');
  const markForm = byId('markForm');
  const markEditor = byId('markEditor');
  const markMember = byId('markMember');
  const tableBody = byId('attendanceRows');
  const status = byId('attendanceNotice');
  const statuses = { present: '出勤', late: '迟到', excused: '请假', absent: '缺勤' };
  const sources = { roster: '名单', code: '口令签到', manual: '教师登记' };
  const headings = ['日期', '节次', '学号', '姓名', '状态', '签到时间', '来源'];
  let batches = [];
  let pageRows = [];
  let currentPage = 1;
  let listVersion = 0;
  let batchesVersion = 0;
  let wallVersion = 0;
  let wallTimer = 0;
  let editingBatch = null;
  let editingRecord = null;
  let markBatchId = null;

  const filters = () => Object.fromEntries(new FormData(filtersForm));
  const selectedBatch = () => batches.find(batch => batch.id === Number(batchSelect.value));
  const percentage = (value, total) => (total ? (100 * value / total).toFixed(1) : '0.0') + '%';

  function cells(row) {
    const label = statuses[row.status] + (row.batchStatus === 2 ? '（批次作废）' : '');
    return [row.signDate, row.lessonNo, row.studentNo, row.studentName, label, row.signTime, sources[row.source]];
  }

  function renderRow(row) {
    const edit = row.batchStatus === 2 ? '—' :
      '<button class="btn" data-record-id="' + row.id + '">补签 / 改状态</button>';
    return '<tr>' + cells(row).map(value => '<td>' + escapeHtml(value || '—') + '</td>').join('') +
      '<td>' + edit + '</td></tr>';
  }

  function displayStats(summary) {
    const metrics = [
      ['名单人次', summary.total],
      ['出勤率', percentage(summary.present + summary.late, summary.total), summary.present + summary.late],
      ['迟到率', percentage(summary.late, summary.total), summary.late],
      ['缺勤人次', summary.absent, summary.absent],
      ['请假人次', summary.excused, summary.excused]
    ];
    byId('attendanceMetrics').innerHTML = metrics.map(([label, value, count]) => {
      const bar = count == null ? '' : '<progress aria-label="' + label + '" title="' + count + ' / ' +
        summary.total + '" max="' + Math.max(summary.total, 1) + '" value="' + count + '"></progress>';
      return '<div><dt>' + label + '</dt><dd>' + value + bar + '</dd></div>';
    }).join('');
    byId('absentDetails').hidden = summary.absent === 0;
    byId('absentList').innerHTML = summary.absentRows.map(row =>
      '<li>' + escapeHtml([row.signDate, row.lessonNo, row.studentNo, row.studentName].filter(Boolean).join(' · ')) + '</li>').join('');
  }

  async function reload(page = 1) {
    if (!classroom.value) return;
    const version = ++listVersion;
    const parameters = filters();
    const [result, stats] = await Promise.all([
      myFetch(M1Ui.url('/api/attendance/records', { ...parameters, page })),
      myFetch(M1Ui.url('/api/attendance/stats', parameters))
    ]);
    if (listVersion !== version) return;
    if (stats.code === 200) displayStats(stats.data);
    if (result.code !== 200) return;
    currentPage = result.data.page;
    pageRows = result.data.rows;
    M1Ui.renderRows(tableBody, pageRows, 8, renderRow);
    M1Ui.pager(result.data);
  }

  function batchLabel(batch) {
    if (batch.status === 2) return '已作废';
    if (batch.status === 0) return '已结束';
    return batch.signType === 'code' ? (batch.codeOpen ? '口令开放' : '口令已过期') : '教师登记';
  }

  function updateBatchActions() {
    const batch = selectedBatch();
    byId('editBatch').disabled = !batch || batch.status === 2;
    byId('closeBatch').disabled = !batch || batch.status !== 1;
    byId('deleteBatch').disabled = !batch || batch.status === 2;
    byId('markNew').disabled = !batch || batch.status === 2;
  }

  async function loadBatches(preserveId = '') {
    const version = ++batchesVersion;
    batches = [];
    batchSelect.replaceChildren(new Option('全部批次', ''));
    updateBatchActions();
    resetWall();
    if (!classroom.value) return;
    const result = await myFetch(M1Ui.url('/api/attendance/batch', { classroomId: classroom.value }));
    if (batchesVersion !== version || result.code !== 200) return;
    batches = result.data;
    for (const batch of batches) {
      batchSelect.add(new Option([batch.signDate, batch.lessonNo, batchLabel(batch)].join(' · '), batch.id));
    }
    if (batches.some(batch => batch.id === Number(preserveId))) batchSelect.value = preserveId;
    updateBatchActions();
    startWall();
    await reload();
  }

  function resetWall() {
    clearInterval(wallTimer);
    wallVersion++;
    byId('wallPeople').replaceChildren();
    byId('wallStatus').textContent = '选择一个批次后显示实时签到。';
  }

  function startWall() {
    resetWall();
    const batchId = Number(batchSelect.value);
    if (!batchId) return;
    const version = wallVersion;
    let pending = false;
    const refresh = async () => {
      if (document.hidden || pending) return;
      pending = true;
      try {
        const result = await myFetch(M1Ui.url('/api/attendance/wall', { batchId }));
        if (version !== wallVersion) return;
        if (result.code !== 200) {
          resetWall();
          byId('wallStatus').textContent = '签到墙加载失败，请重新选择批次。';
          return;
        }
        const { batch, signed } = result.data;
        const progress = [batch.lessonNo, batchLabel(batch), '到场 ' + signed.length + ' 人'];
        if (batch.codeOpen) progress.push('口令 ' + batch.code, '有效至 ' + batch.expiresAt);
        byId('wallStatus').textContent = progress.join(' · ');
        byId('wallPeople').innerHTML = signed.map(person =>
          '<div><span class="m1-avatar" aria-hidden="true">' + escapeHtml(Array.from(person.name || '同')[0]) +
          '</span><strong>' + escapeHtml(person.name) + '</strong><br><span class="muted">' +
          escapeHtml(statuses[person.status]) + ' ' + escapeHtml(person.signTime || '') + '</span></div>').join('');
      } finally {
        pending = false;
      }
    };
    wallTimer = setInterval(refresh, 3000);
    refresh();
  }

  function openBatchEditor(batch) {
    if (!classroom.value) return M1Ui.notice(status, '请先选择课堂', true);
    editingBatch = batch?.id ?? null;
    batchForm.reset();
    byId('batchOptions').hidden = !!batch;
    byId('durationRow').hidden = false;
    byId('batchEditorTitle').textContent = batch ? '编辑考勤节次' : '新建考勤批次';
    byId('lessonNo').value = batch?.lessonNo || '';
    batchEditor.showModal();
  }

  filtersForm.addEventListener('submit', event => { event.preventDefault(); reload(); });
  classroom.addEventListener('change', () => { listVersion++; M1Ui.notice(status, ''); loadBatches(); });
  batchSelect.addEventListener('change', () => { updateBatchActions(); startWall(); reload(); });
  byId('previousPage').addEventListener('click', () => reload(currentPage - 1));
  byId('nextPage').addEventListener('click', () => reload(currentPage + 1));
  byId('createBatch').addEventListener('click', () => openBatchEditor());
  byId('editBatch').addEventListener('click', () => openBatchEditor(selectedBatch()));
  byId('cancelBatch').addEventListener('click', () => batchEditor.close());
  byId('cancelMark').addEventListener('click', () => markEditor.close());
  byId('signType').addEventListener('change', event => {
    byId('durationRow').hidden = event.target.value !== 'code';
  });

  batchForm.addEventListener('submit', event => {
    event.preventDefault();
    M1Ui.busy(event.submitter, async () => {
      const form = Object.fromEntries(new FormData(batchForm));
      const payload = editingBatch ? { lessonNo: form.lessonNo } : {
        classroomId: Number(classroom.value), lessonNo: form.lessonNo, signDate: form.signDate || null,
        signType: form.signType, durationMinutes: Number(form.durationMinutes)
      };
      const result = await myFetch('/api/attendance/batch' + (editingBatch ? '/' + editingBatch : ''),
        editingBatch ? 'PUT' : 'POST', payload);
      if (result.code === 200) {
        batchEditor.close();
        M1Ui.notice(status, result.msg);
        await loadBatches(editingBatch ?? result.data.id);
      }
    });
  });

  for (const [element, method, question] of [
    ['closeBatch', 'PUT', '结束后学生无法使用该批次签到。确认结束？'],
    ['deleteBatch', 'DELETE', '空批次将删除，有考勤明细的批次将作废并保留记录。确认继续？']
  ]) {
    byId(element).addEventListener('click', async event => {
      const current = selectedBatch();
      if (!current || !confirm(question)) return;
      await M1Ui.busy(event.currentTarget, async () => {
        const result = await myFetch('/api/attendance/batch/' + current.id, method,
          method === 'PUT' ? { close: true } : undefined);
        if (result.code === 200) {
          M1Ui.notice(status, result.msg);
          await loadBatches(method === 'PUT' || result.data.voided ? current.id : '');
        }
      });
      updateBatchActions();
    });
  }

  function openMark(record, selectedId) {
    editingRecord = record?.id ?? null;
    markBatchId = record?.batchId ?? selectedId;
    byId('markMemberRow').hidden = !!record;
    byId('markStudent').textContent = record?.studentName || '';
    byId('markStatus').value = record?.status || 'present';
    markEditor.showModal();
  }

  tableBody.addEventListener('click', event => {
    const button = event.target.closest('button[data-record-id]');
    if (!button) return;
    const record = pageRows.find(row => row.id === Number(button.dataset.recordId));
    if (record) openMark(record);
  });

  byId('markNew').addEventListener('click', event => {
    const current = selectedBatch();
    if (!current) return;
    M1Ui.busy(event.currentTarget, async () => {
      const members = await M1Ui.allRows('/api/member/list', { classroomId: current.classroomId });
      if (!members || selectedBatch()?.id !== current.id) return;
      if (!members.length) return M1Ui.notice(status, '课堂暂无成员，请先维护班级名单。', true);
      markMember.replaceChildren(...members.map(member =>
        new Option((member.studentNo || '—') + ' · ' + member.studentName, member.id)));
      openMark(null, current.id);
    });
  });

  markForm.addEventListener('submit', event => {
    event.preventDefault();
    M1Ui.busy(event.submitter, async () => {
      const result = await myFetch('/api/attendance/record', 'PUT', {
        batchId: markBatchId, recordId: editingRecord, memberId: editingRecord ? null : Number(markMember.value),
        status: byId('markStatus').value
      });
      if (result.code === 200) {
        markEditor.close();
        M1Ui.notice(status, result.msg);
        await reload(currentPage);
      }
    });
  });

  function summarize(rows) {
    const groups = new Map();
    for (const row of rows) {
      if (row.batchStatus === 2) continue;
      for (const [dimension, id, name] of [
        ['按批次', row.batchId, row.signDate + ' ' + row.lessonNo],
        ['按学生', row.studentId || 'member-' + row.memberId, (row.studentNo || '—') + ' ' + row.studentName]
      ]) {
        const key = dimension + id;
        if (!groups.has(key)) groups.set(key, { dimension, name, present: 0, late: 0, excused: 0, absent: 0 });
        groups.get(key)[row.status]++;
      }
    }
    return [...groups.values()].map(group => {
      const total = group.present + group.late + group.excused + group.absent;
      return [group.dimension, group.name, total, group.present, group.late, group.excused, group.absent,
        percentage(group.present + group.late, total)];
    });
  }

  for (const [id, mode] of [['exportAttendance', 'details'], ['exportSummary', 'summary'], ['printAttendance', 'print']]) {
    byId(id).addEventListener('click', event => {
      if (!classroom.value) return M1Ui.notice(status, '请先选择课堂', true);
      const title = classroom.selectedOptions[0].text + '考勤表';
      M1Ui.busy(event.currentTarget, async () => {
        const rows = await M1Ui.allRows('/api/attendance/records', filters());
        if (!rows) return;
        if (mode === 'print') return M1Ui.print(title, M1Ui.table(headings, rows.map(cells)));
        if (mode === 'details') return M1Ui.csv('考勤明细.csv', headings, rows.map(cells));
        M1Ui.csv('考勤汇总.csv',
          ['维度', '分组', '总人次', '出勤', '迟到', '请假', '缺勤', '出勤率'], summarize(rows));
      });
    });
  }

  M1Ui.classrooms(classroom, user).then(ready => { if (ready) loadBatches(); });
})();
