JSON.stringify({
  cells: [...document.querySelectorAll('.editable-table th, .editable-table td')].map((e, i) => {
    const r = e.getBoundingClientRect();
    return { i, t: e.textContent.trim(), x: Math.round((r.left + r.width / 2) * 10) / 10, y: Math.round((r.top + r.height / 2) * 10) / 10 };
  }),
  btns: [...document.querySelectorAll('.tt-btn')].map(e => {
    const r = e.getBoundingClientRect();
    return { act: e.getAttribute('data-act'), x: Math.round((r.left + r.width / 2) * 10) / 10, y: Math.round((r.top + r.height / 2) * 10) / 10 };
  }),
  taskCheckboxes: document.querySelectorAll('.task-checkbox').length,
  taskDone: document.querySelectorAll('li.task-done').length,
  tables: document.querySelectorAll('table').length
})
