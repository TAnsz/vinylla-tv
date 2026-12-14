/* 占位 VinyllaNav：接口与界面二的契约一致（defineArea/setItems/focus/restore + onFocusEnter/onPress/onBack 回调）
   界面二正式版出来后整文件替换，页面代码不动。 */
(function () {
  var areas = {};        // id -> {axis, itemCount, columnsPerRow, exitKeys, keys[]}
  var focused = null;    // 当前 key，唯一事实源
  var focusables = [];   // DOM 里的 data-focusable 元素，按注册顺序
  var elByKey = {};      // key -> element

  function keyIndex(area, key) { return area.keys.indexOf(key); }

  function apply(key) {
    focusables.forEach(function (el) { el.removeAttribute('data-focused'); });
    focused = key;
    var el = elByKey[key];
    if (el) {
      el.setAttribute('data-focused', '');
      // 滚动跟随：由 key 算 offset（禁 scrollIntoView 由上层保证；这里用块级对齐的简化版）
      var r = el.getBoundingClientRect();
      if (r.top < 0) el.scrollIntoView({ block: 'nearest' });
      else if (r.bottom > innerHeight) el.scrollIntoView({ block: 'nearest' });
    }
    if (window.onFocusEnter) window.onFocusEnter(key);
  }

  window.VinyllaNav = {
    defineArea: function (id, spec) { areas[id] = Object.assign({ keys: [] }, spec); },
    setItems: function (id, keys) {
      if (!areas[id]) areas[id] = { keys: [] };
      areas[id].keys = keys;
      // key -> element 重建（按出现顺序，占位实现以 area 前缀匹配 data-focusable 元素）
      var prefix = id.split(':')[1] || '';
      var els = Array.from(document.querySelectorAll('[data-focusable]'));
      els.forEach(function (el) {
        var idx = null;
        if (id.endsWith('kbd')) { var k = el.dataset.key; if (k) idx = 'ABCDEFGHIJKLMNOPQRSTUVWXYZ'.indexOf(k); }
        if (idx == null) { // 按文档顺序取该 area 对应的剩余元素
          var m = el.getAttribute('data-key') || el.textContent;
          idx = null;
        }
      });
      // 简化：占位实现直接把该 area 元素按顺序绑定（keyboard 特判 data-key）
      keys.forEach(function (key, i) {
        var a = id.split(':')[0], b = id.split(':')[1];
        var pool;
        if (b === 'kbd') pool = Array.from(document.querySelectorAll('.kbd-key'));
        else pool = els.filter(function (e) {
          // 用 data-nav 区分导航，不把 tab 算进内容区
          return !e.closest('[data-nav]');
        });
        if (pool[i]) elByKey[key] = pool[i];
      });
    },
    focus: function (key) { apply(key); },
    restore: function (pageKey) { /* 占位：不记忆 */ },
    current: function () { return focused; },
    move: function (dir) {
      // 找 focused 所在 area，按 axis 移动；越界走 exitKeys（占位只支持 y/x/grid）
      if (!focused) { var first = Object.keys(elByKey)[0]; if (first) apply(first); return; }
      var areaId = null;
      for (var id in areas) { if (areas[id].keys.indexOf(focused) >= 0) { areaId = id; break; } }
      if (!areaId) return;
      var area = areas[areaId], i = keyIndex(area, focused), ni = i;
      var cols = area.columnsPerRow || 1;
      if (area.axis === 'x') ni = i + (dir === 'right' ? 1 : dir === 'left' ? -1 : 0);
      else if (area.axis === 'y') ni = i + (dir === 'down' ? 1 : dir === 'up' ? -1 : 0);
      else { // grid
        if (dir === 'left') ni = i - 1;
        else if (dir === 'right') ni = i + 1;
        else if (dir === 'up') ni = i - cols;
        else if (dir === 'down') ni = i + cols;
      }
      if (ni < 0 || ni >= area.keys.length) {
        var exit = (area.exitKeys || {})[dir];
        if (exit) { // 跳到目标区第一个/最后元素
          var t = areas[exit]; if (t && t.keys.length) { apply(dir === 'up' || dir === 'left' ? t.keys[t.keys.length - 1] : t.keys[0]); }
        }
        return;
      }
      apply(area.keys[ni]);
    },
    press: function () { if (focused && window.onPress) window.onPress(focused); },
    back: function () { if (window.onBack) { if (window.onBack() !== true) { /* 壳退 app */ } } else { } }
  };

  // 点击也走 press（便于浏览器自测）
  document.addEventListener('click', function (e) {
    var el = e.target.closest('[data-focusable]');
    if (!el) return;
    for (var k in elByKey) if (elByKey[k] === el) { apply(k); window.VinyllaNav.press(); return; }
  });
})();
