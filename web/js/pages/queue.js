/* 队列抽屉：本地队列数据由 VinyllaApp 提供，BACK 只关抽屉 */
(function () {
  var el = document.getElementById('qlist');
  function fmt(s) { return Math.floor(s / 60) + ':' + String(s % 60).padStart(2, '0'); }
  var queue = (window.VinyllaApp && window.VinyllaApp.queue) ? window.VinyllaApp.queue() : [
    { id: '1', title: '晴天', artist: '周杰伦', duration: 269 },
    { id: '2', title: '七里香', artist: '周杰伦', duration: 296 },
    { id: '3', title: '童话镇', artist: '陈一发儿', duration: 245 },
    { id: '4', title: '消愁', artist: '毛不易', duration: 257 }
  ];
  var cur = window.VinyllaApp ? window.VinyllaApp.currentIndex() : 0;
  queue.forEach(function (s, i) {
    var row = document.createElement('div');
    row.className = 'qrow glass-l1';
    row.setAttribute('data-focusable', ''); row.setAttribute('tabindex', '-1');
    row.style.background = i === cur ? 'rgba(255,255,255,.9)' : '';
    row.innerHTML = '<span class="num" style="font-weight:700;width:22px;color:' + (i === cur ? 'var(--accent)' : 'var(--ink-2)') + '">' + String(i + 1).padStart(2, '0') + '</span>' +
      '<span class="t-body" style="flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap">' + s.title + '</span>' +
      '<span class="t-caption t-2 num">' + fmt(s.duration) + '</span>';
    row.onclick = function () { if (window.VinyllaApp) window.VinyllaApp.playIndex(i); };
    el.appendChild(row);
  });
  document.getElementById('btn-close').onclick = function () { history.back(); };
  if (window.VinyllaNav) {
    window.VinyllaNav.defineArea('queue:rows', { axis: 'y', itemCount: queue.length, exitKeys: {} });
    window.VinyllaNav.setItems('queue:rows', queue.map(function (_, i) { return 'queue:rows:' + i; }));
    window.VinyllaNav.focus('queue:rows:' + Math.max(0, cur));
  }
})();
