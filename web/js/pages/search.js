/* 搜索页：键盘 + 热搜 + 最近搜索（无第二份焦点 index，区域交给 VinyllaNav） */
(function () {
  var KEYS = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ'.split('');
  var q = '';
  var kbd = document.getElementById('kbd');
  var qEl = document.getElementById('q');

  KEYS.forEach(function (k) {
    var b = document.createElement('button');
    b.className = 'kbd-key glass-l1';
    b.setAttribute('data-focusable', '');
    b.setAttribute('tabindex', '-1');
    b.textContent = k;
    b.dataset.key = k;
    b.onclick = function () { add(k); };
    kbd.appendChild(b);
  });

  function add(ch) { q += ch; paint(); }
  function paint() { qEl.textContent = q || ' '; }

  document.querySelectorAll('[data-act]').forEach(function (btn) {
    var act = btn.dataset.act;
    btn.onclick = function () {
      if (act === 'clear') q = '';
      if (act === 'space') q += ' ';
      if (act === 'del') q = q.slice(0, -1);
      if (act === 'go') go();
      paint();
    };
  });

  function go() {
    if (!q.trim()) return;
    if (window.VinyllaApp) window.VinyllaApp.goSearch(q.trim());
  }

  function renderList(el, items, prefix) {
    el.innerHTML = '';
    items.forEach(function (t, i) {
      var b = document.createElement('button');
      b.className = 'glass-l1';
      b.setAttribute('data-focusable', '');
      b.setAttribute('tabindex', '-1');
      b.style.cssText = 'height:36px;border-radius:12px;display:flex;align-items:center;gap:10px;padding:0 14px;overflow:hidden;';
      if (t.indexOf('🔥') >= 0 || i < 2) b.innerHTML = '<span class="num" style="color:var(--primary);font-weight:700">' + String(i + 1).padStart(2, '0') + '</span>';
      b.insertAdjacentHTML('beforeend', '<span class="t-caption" style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap">' + t + '</span>');
      b.onclick = function () { q = t.replace(/^\d+/, '').split(' · ')[0].replace(' 🔥', '').trim(); paint(); go(); };
      el.appendChild(b);
    });
  }

  var hot = ['晴天 · 周杰伦', '七里香 · 周杰伦', '稻香 · 周杰伦', '夜曲 · 周杰伦',
             '花海 · 周杰伦', '告白气球 · 周杰伦', '她说 · 林俊杰', '爱人错过 · 告五人'];
  var recent = ['周杰伦', '夜曲', '粤语老歌', '林俊杰 她说', '告五人'];
  renderList(document.getElementById('hot'), hot, 'hot');
  renderList(document.getElementById('recent'), recent, 'recent');

  /* 区域注册：键盘 grid 6 列、热搜 2 列、最近一行 */
  if (window.VinyllaNav) {
    window.VinyllaNav.defineArea('search:kbd', { axis: 'grid', itemCount: 26, columnsPerRow: 6, exitKeys: { down: 'search:acts' } });
    window.VinyllaNav.defineArea('search:acts', { axis: 'x', itemCount: 4, exitKeys: { up: 'search:kbd' } });
    window.VinyllaNav.defineArea('search:hot', { axis: 'grid', itemCount: 8, columnsPerRow: 2, exitKeys: { down: 'search:recent', left: 'search:kbd' } });
    window.VinyllaNav.defineArea('search:recent', { axis: 'x', itemCount: 5, exitKeys: { up: 'search:hot' } });
    var keys = [];
    for (var i = 0; i < 26; i++) keys.push('search:kbd:' + i);
    window.VinyllaNav.setItems('search:kbd', keys);
    window.VinyllaNav.setItems('search:acts', ['search:acts:0', 'search:acts:1', 'search:acts:2', 'search:acts:3']);
    var hotKeys = []; for (var j = 0; j < 8; j++) hotKeys.push('search:hot:' + j);
    window.VinyllaNav.setItems('search:hot', hotKeys);
    var recKeys = []; for (var k = 0; k < 5; k++) recKeys.push('search:recent:' + k);
    window.VinyllaNav.setItems('search:recent', recKeys);
  }
})();
