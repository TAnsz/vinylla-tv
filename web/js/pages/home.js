/* 首页数据与行渲染（走 window.Native.api，fixture 兜底） */
(function () {
  const rowsEl = document.getElementById('rows');
  function fmt(s) { return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); }
  function render(songs) {
    rowsEl.innerHTML = '';
    songs.slice(0, 6).forEach((s, i) => {
      const row = document.createElement('div');
      row.className = 'glass-l1';
      row.setAttribute('data-focusable', '');
      row.setAttribute('tabindex', '-1');
      row.style.cssText = 'height:44px;border-radius:12px;display:flex;align-items:center;gap:16px;padding:0 16px;';
      row.innerHTML =
        '<span class="num" style="font-size:14px;font-weight:700;color:' + (i < 3 ? 'var(--primary)' : 'var(--ink-2)') + ';width:24px">' + String(i + 1).padStart(2, '0') + '</span>' +
        '<span class="t-body" style="flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">' + s.title + '</span>' +
        '<span class="t-caption t-2" style="max-width:200px;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">' + s.artist + '</span>' +
        '<span class="t-caption t-2 num">' + fmt(s.duration) + '</span>';
      rowsEl.appendChild(row);
    });
    if (window.VinyllaNav && window.VinyllaNav.setItems) {
      window.VinyllaNav.setItems('home:list', rowsEl.children.length ? Array.from(rowsEl.children).map(function (el, i) { return 'home:list:' + i; }) : []);
    }
  }
  function load() {
    if (window.Native && window.Native.api) {
      window.Native.api('/api/toplist', { board: 'tx_hot', size: 6 }).then(render).catch(function () { render(fallback()); });
    } else { render(fallback()); }
  }
  function fallback() {
    return [
      { id: '1', title: '晴天', artist: '周杰伦', duration: 269 },
      { id: '2', title: '七里香', artist: '周杰伦', duration: 296 },
      { id: '3', title: '童话镇', artist: '陈一发儿', duration: 245 },
      { id: '4', title: '消愁', artist: '毛不易', duration: 257 },
      { id: '5', title: '平凡之路', artist: '朴树', duration: 308 },
      { id: '6', title: '海阔天空', artist: 'Beyond', duration: 326 }
    ];
  }
  load();
})();
