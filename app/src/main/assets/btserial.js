(function () {
  if (window.__btInstalled) return; window.__btInstalled = true;
  var cbs = {}, n = 0, ctrl = null, pre = [];
  function b2u(b) { var s = atob(b), u = new Uint8Array(s.length); for (var i = 0; i < s.length; i++) u[i] = s.charCodeAt(i); return u; }
  function u2b(u) { var s = ''; for (var i = 0; i < u.length; i++) s += String.fromCharCode(u[i]); return btoa(s); }
  window.__btPicked = function (id, ok, msg) {
    var c = cbs[id]; delete cbs[id];
    if (c) ok ? c.res(msg) : c.rej(new DOMException(msg, 'NotFoundError'));
  };
  window.__btRx = function (b) {
    var u = b2u(b);
    if (ctrl) { try { ctrl.enqueue(u); } catch (e) {} } else pre.push(u);
  };
  window.__btClosed = function () { if (ctrl) { try { ctrl.close(); } catch (e) {} ctrl = null; } };
  function Port(name) { this.name = name; this.readable = null; this.writable = null; }
  Port.prototype.open = function () {
    this.readable = new ReadableStream({
      start: function (c) { ctrl = c; pre.forEach(function (u) { c.enqueue(u); }); pre = []; },
      cancel: function () { ctrl = null; }
    });
    this.writable = new WritableStream({
      write: function (ch) {
        if (typeof ch === 'string') ch = new TextEncoder().encode(ch);
        Android.write(u2b(ch));
      }
    });
    return Promise.resolve();
  };
  Port.prototype.close = function () { Android.close(); ctrl = null; return Promise.resolve(); };
  Port.prototype.forget = Port.prototype.close;
  Port.prototype.getInfo = function () { return {}; };
  Port.prototype.setSignals = function () { return Promise.resolve(); };
  var serial = {
    requestPort: function () {
      return new Promise(function (res, rej) {
        var id = ++n; cbs[id] = { res: function (m) { res(new Port(m)); }, rej: rej };
        Android.pick(id);
      });
    },
    getPorts: function () { return Promise.resolve([]); },
    addEventListener: function () {}, removeEventListener: function () {}
  };
  var origClick = HTMLAnchorElement.prototype.click;
  HTMLAnchorElement.prototype.click = function () {
    var a = this;
    if (a.download && a.href && a.href.indexOf('blob:') === 0) {
      fetch(a.href).then(function (r) { return r.blob(); }).then(function (b) {
        var fr = new FileReader();
        fr.onload = function () { Android.save(a.download, String(fr.result).split(',')[1] || ''); };
        fr.readAsDataURL(b);
      });
      return;
    }
    return origClick.call(a);
  };
  Object.defineProperty(navigator, 'serial', { value: serial, configurable: true });
})();
