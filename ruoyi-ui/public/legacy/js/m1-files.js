(() => {
  const user = checkLogin();
  if (!user) return;
  fillUser();

  const byId = id => document.getElementById(id);
  const isTeacher = user.role === 'teacher';
  const filtersForm = byId('fileFilters');
  const classroom = byId('fileClassroom');
  const body = byId('fileRows');
  const status = byId('fileNotice');
  const editor = byId('fileEditor');
  const editorForm = byId('fileForm');
  const input = byId('fileInput');
  const detail = byId('fileDetails');
  const captions = ['文件名', '课堂', '类型', '大小', '上传人', '可见范围', '下载次数', '上传时间', 'SHA-256'];
  let currentPage = 1;
  let requestVersion = 0;
  let detailVersion = 0;
  let pageFiles = [];
  let editing = null;
  let openFileId = null;
  let uploadLimit = 1024 * 1024;

  const filters = () => Object.fromEntries(new FormData(filtersForm));
  const fileUrl = id => '/api/file/' + id;

  function sizeLabel(bytes) {
    if (bytes < 1024) return bytes + ' B';
    if (bytes < 1024 * 1024) return (bytes / 1024).toFixed(1) + ' KB';
    return (bytes / (1024 * 1024)).toFixed(1) + ' MB';
  }

  function cells(row) {
    return [row.name, row.classroomName || '—', row.type, sizeLabel(row.size), row.uploader,
      row.visibility === 'classroom' ? '课堂成员' : '仅自己', row.downloads, row.createTime, row.sha256];
  }

  function renderRow(row) {
    const labels = isTeacher ? ['下载', '详情', '设置', '删除'] : ['下载', '详情'];
    const actions = labels.map(label =>
      '<button class="btn" data-action="' + label + '" data-id="' + row.id + '">' + label + '</button>').join('');
    return '<tr>' + cells(row).slice(0, 7).map(value => '<td>' + escapeHtml(value ?? '—') + '</td>').join('') +
      '<td>' + actions + '</td></tr>';
  }

  function displaySummary(summary) {
    uploadLimit = summary.maxBytes;
    const metrics = [['文件数', summary.count], ['存储占用', sizeLabel(summary.bytes)], ['下载次数', summary.downloads]];
    let content = metrics.map(([label, value]) => '<div><dt>' + label + '</dt><dd>' + value + '</dd></div>').join('');
    for (const [type, bytes] of Object.entries(summary.bytesByType)) {
      content += '<div><dt>' + escapeHtml(type.toUpperCase()) + ' 占用</dt><dd>' + sizeLabel(bytes) +
        '<progress aria-label="存储占比" title="' + sizeLabel(bytes) + ' / ' + sizeLabel(summary.bytes) +
        '" value="' + bytes + '" max="' + Math.max(1, summary.bytes) + '"></progress></dd></div>';
    }
    byId('fileMetrics').innerHTML = content;
    byId('fileLimit').textContent = '单个文件最多 ' + sizeLabel(uploadLimit) + '。支持 PDF、Office、JPG、PNG、UTF-8 TXT 和 CSV。';
  }

  async function reload(page = 1) {
    const version = ++requestVersion;
    const parameters = filters();
    const [result, summary] = await Promise.all([
      myFetch(M1Ui.url('/api/file/list', { ...parameters, page })),
      myFetch(M1Ui.url('/api/file/summary', parameters))
    ]);
    if (version !== requestVersion) return;
    if (summary.code === 200) displaySummary(summary.data);
    if (result.code !== 200) return;
    currentPage = result.data.page;
    pageFiles = result.data.rows;
    M1Ui.renderRows(body, pageFiles, 8, renderRow);
    M1Ui.pager(result.data);
  }

  function openEditor(row) {
    editing = row?.id ?? null;
    editorForm.reset();
    byId('fileEditorTitle').textContent = row ? '修改文件设置' : '上传文件';
    byId('fileInputRow').hidden = !!row;
    input.disabled = !!row;
    input.required = !row;
    byId('editClassroom').value = String(row?.classroomId ?? (row ? '' : classroom.value));
    byId('fileVisibility').value = row?.visibility || 'private';
    M1Ui.notice(byId('fileEditorNotice'), '');
    editor.showModal();
  }

  async function openDetails(id) {
    const version = ++detailVersion;
    const result = await myFetch(fileUrl(id));
    if (version !== detailVersion || result.code !== 200) return;
    const { file, references } = result.data;
    openFileId = file.id;
    const fields = captions.map((label, index) => [label, cells(file)[index]]);
    byId('fileDetailsContent').innerHTML = M1Ui.table(['项目', '内容'], fields);
    byId('fileReferences').hidden = !isTeacher;
    byId('fileReferenceForm').hidden = true;
    if (isTeacher) {
      byId('fileReferenceList').innerHTML = references.length ? references.map(reference =>
        '<li>' + escapeHtml(reference.title || '已删除的题目') + ' <button type="button" class="btn" data-reference-id="' +
        reference.id + '">解绑</button></li>').join('') : '<li>暂无题目引用</li>';
      if (file.classroomId && file.classroomName) {
        const questions = await myFetch(M1Ui.url('/api/exercise/list', { classroomId: file.classroomId }));
        if (version !== detailVersion) return;
        if (questions.code === 200 && questions.data.length) {
          const existing = new Set(references.map(reference => reference.exerciseId));
          const available = questions.data.filter(question => !existing.has(question.id));
          byId('fileExercise').replaceChildren(...available.map(question => new Option(question.title, question.id)));
          byId('fileReferenceForm').hidden = available.length === 0;
        }
      }
    }
    if (!detail.open) detail.showModal();
  }

  filtersForm.addEventListener('submit', event => { event.preventDefault(); reload(); });
  byId('previousPage').addEventListener('click', () => reload(currentPage - 1));
  byId('nextPage').addEventListener('click', () => reload(currentPage + 1));
  byId('uploadFile').addEventListener('click', () => openEditor());
  byId('cancelFileEdit').addEventListener('click', () => editor.close());

  editorForm.addEventListener('submit', event => {
    event.preventDefault();
    const scope = Number(byId('editClassroom').value) || null;
    const visibility = byId('fileVisibility').value;
    const editorNotice = byId('fileEditorNotice');
    if (!scope && visibility === 'classroom') return M1Ui.notice(editorNotice, '请选择共享课堂', true);
    if (!editing && input.files[0]?.size > uploadLimit) {
      return M1Ui.notice(editorNotice, '文件超过 ' + sizeLabel(uploadLimit), true);
    }
    M1Ui.busy(event.submitter, async () => {
      const result = editing ? await myFetch(fileUrl(editing), 'PUT', { classroomId: scope, visibility }) :
        await M1Ui.transfer('/api/file/upload', 'POST', new FormData(editorForm));
      if (result.code !== 200) return M1Ui.notice(editorNotice, result.msg, true);
      editor.close();
      M1Ui.notice(status, result.msg);
      await reload();
    });
  });

  body.addEventListener('click', event => {
    const button = event.target.closest('button[data-id]');
    if (!button) return;
    const row = pageFiles.find(file => file.id === Number(button.dataset.id));
    if (!row) return;
    if (button.dataset.action === '设置') return openEditor(row);
    M1Ui.busy(button, async () => {
      if (button.dataset.action === '详情') return openDetails(row.id);
      if (button.dataset.action === '下载') {
        const result = await M1Ui.transfer(fileUrl(row.id) + '/download', 'GET', undefined, row.name);
        if (result.code !== 200) return M1Ui.notice(status, result.msg, true);
        await reload(currentPage);
        return;
      }
      if (!confirm('有引用时只解绑，清除引用后再次删除才会移除文件。确认继续？')) return;
      const result = await myFetch(fileUrl(row.id), 'DELETE');
      if (result.code === 200) {
        M1Ui.notice(status, result.msg);
        await reload();
      }
    });
  });

  byId('fileReferenceForm').addEventListener('submit', event => {
    event.preventDefault();
    const id = openFileId;
    M1Ui.busy(event.submitter, async () => {
      const result = await myFetch(fileUrl(id) + '/references', 'POST', { exerciseId: Number(byId('fileExercise').value) });
      if (result.code === 200) openDetails(id);
    });
  });

  byId('fileReferenceList').addEventListener('click', event => {
    const button = event.target.closest('button[data-reference-id]');
    if (!button || !confirm('解除该题目的文件引用？')) return;
    const id = openFileId;
    M1Ui.busy(button, async () => {
      const result = await myFetch(fileUrl(id) + '/references/' + button.dataset.referenceId, 'DELETE');
      if (result.code === 200) openDetails(id);
    });
  });

  for (const [id, mode] of [['exportFiles', 'csv'], ['printFiles', 'print']]) {
    byId(id).addEventListener('click', event => {
      M1Ui.busy(event.currentTarget, async () => {
        const rows = await M1Ui.allRows('/api/file/list', filters());
        if (!rows) return;
        if (mode === 'csv') return M1Ui.csv('文件清单.csv', captions, rows.map(cells));
        M1Ui.print('文件移交清单', M1Ui.table(captions.slice(0, 8), rows.map(row => cells(row).slice(0, 8))));
      });
    });
  }

  if (isTeacher) {
    byId('uploadFile').hidden = false;
    byId('classroomFilterRow').hidden = false;
    M1Ui.classrooms(classroom, user).then(() => {
      for (const option of [...classroom.options].slice(1)) {
        byId('editClassroom').add(new Option(option.text, option.value));
      }
      classroom.options[0].text = '全部课堂';
      classroom.value = '';
    });
  }
  reload();
})();
