/* 设置页：无服务端地址时顶部横幅 + 引导扫码；字段编辑走壳 */
(function () {
  var banner = document.getElementById('banner');
  var pair = document.getElementById('pair-panel');

  function refresh() {
    var cfg = (window.Native && window.Native.config) ? window.Native.config() : { configured: true };
    banner.style.display = cfg.configured ? 'none' : 'block';
    if (cfg.server) document.getElementById('f-server').textContent = cfg.server;
    if (cfg.quality) document.getElementById('f-quality').textContent = cfg.quality;
  }
  refresh();

  document.querySelectorAll('[data-act="test"]').forEach(function (row) {
    row.onclick = function () {
      var el = document.getElementById('test-result');
      el.textContent = '测试中…';
      if (window.Native && window.Native.api) {
        window.Native.api('/health', {}).then(function () {
          el.textContent = '✓ 连接正常'; el.style.color = 'var(--ok)';
        }).catch(function (e) {
          el.textContent = '✗ 失败' + (e && e.code ? ' code=' + e.code : ''); el.style.color = 'var(--err)';
        });
      } else { el.textContent = '（壳未接入）'; }
    };
  });
  document.querySelectorAll('[data-act="pair"]').forEach(function (row) {
    row.onclick = function () {
      pair.style.display = 'flex';
      if (window.Native && window.Native.showPair) {
        window.Native.showPair();
      }
      if (window.Native && window.Native.pairUrl) {
        window.Native.pairUrl().then(function (u) {
          document.getElementById('pair-url').textContent = u;
          document.getElementById('qr').src = 'https://api.qrserver.com/v1/create-qr-code/?size=320x320&data=' + encodeURIComponent(u);
        });
      }
    };
  });

  if (window.VinyllaNav) {
    var items = ['settings:server', 'settings:token', 'settings:quality', 'settings:test', 'settings:pair'];
    window.VinyllaNav.defineArea('settings:rows', { axis: 'y', itemCount: 5, exitKeys: {} });
    window.VinyllaNav.setItems('settings:rows', items);
    window.VinyllaNav.focus(items[0]);
  }
})();
