// 报表页面的小工具：写表格、分页、下载 CSV 和打印。
function reportTable(table, columns, rows) {
  const head = table.tHead || table.createTHead();
  head.replaceChildren();
  const header = head.insertRow();
  for (const column of columns) {
    const th = document.createElement('th');
    th.scope = 'col';
    th.textContent = column;
    header.appendChild(th);
  }

  const body = table.tBodies[0] || table.createTBody();
  body.replaceChildren();
  for (const values of rows) {
    const row = body.insertRow();
    for (const value of values) {
      const cell = row.insertCell();
      if (value instanceof Node) cell.appendChild(value);
      else cell.textContent = value ?? '';
    }
  }
}

function reportPagination(table, controls, pageSize = 10) {
  const rows = Array.from(table.tBodies[0].rows);
  const pageCount = Math.ceil(rows.length / pageSize);
  controls.replaceChildren();
  if (pageCount <= 1) return;

  let page = 1;
  const previous = document.createElement('button');
  const next = document.createElement('button');
  const status = document.createElement('span');
  previous.className = next.className = 'btn';
  previous.textContent = '上一页';
  next.textContent = '下一页';
  previous.onclick = () => show(page - 1);
  next.onclick = () => show(page + 1);
  controls.append(previous, status, next);

  function show(number) {
    page = number;
    rows.forEach((row, index) => row.classList.toggle('outside-page', Math.floor(index / pageSize) + 1 !== page));
    status.textContent = '第 ' + page + ' / ' + pageCount + ' 页';
    previous.disabled = page === 1;
    next.disabled = page === pageCount;
  }

  show(1);
}

function reportCsv(name, columns, rows) {
  const lines = [columns, ...rows].map(values => values.map(value => {
    let text = String(value ?? '');
    if (/^[=+@\-\t\r\n]/.test(text)) text = "'" + text;
    return '"' + text.replaceAll('"', '""') + '"';
  }).join(','));
  const url = URL.createObjectURL(new Blob(['\uFEFF', lines.join('\r\n'), '\r\n'], {type: 'text/csv;charset=UTF-8'}));
  const link = document.createElement('a');
  link.href = url;
  link.download = name + '.csv';
  link.click();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}

function reportPrint() {
  document.querySelector('.print-date').textContent = '打印时间 ' + new Date().toLocaleString('zh-CN');
  window.print();
}

async function reportClassrooms(select, user) {
  const result = await myFetch('/api/classroom/list?teacherId=' + user.userId);
  if (result.code !== 200) return;
  for (const classroom of result.data) {
    select.add(new Option(classroom.name, classroom.id));
  }
}

function reportChart(element, rows, max) {
  element.replaceChildren();
  for (const [label, value, suffix] of rows) {
    const li = document.createElement('li');
    const title = document.createElement('span');
    const bar = document.createElement('progress');
    const number = document.createElement('span');
    title.textContent = label;
    number.textContent = value + suffix;
    bar.max = max || 1;
    bar.value = value;
    bar.setAttribute('aria-label', label);
    li.title = label + ' ' + number.textContent;
    li.append(title, bar, number);
    element.appendChild(li);
  }
}
