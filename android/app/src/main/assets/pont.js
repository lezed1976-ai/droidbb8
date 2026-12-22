// Remplace, dans l'appli Android, les fonctions de Chrome absentes d'une WebView : Bluetooth, voix, presse-papiers.
(() => {
  const P = window.PontAndroid; if (!P) return;
  let n = 0; const att = {}, car = {}; let bt = null, sess = null;
  const appel = (ms, m, ...a) => new Promise((ok, ko) => {
    const id = ++n, t = ms && setTimeout(() => { delete att[id]; ko(new DOMException('délai dépassé', 'NetworkError')); }, ms);
    att[id] = [ok, ko, t]; P[m](id, ...a);
  });
  const enHex = v => [...new Uint8Array(v.buffer || v, v.byteOffset || 0, v.byteLength)].map(b => b.toString(16).padStart(2, '0')).join('');
  const deHex = h => new DataView(Uint8Array.from(h.match(/../g) || [], x => parseInt(x, 16)).buffer);
  const caract = u => car[u] = { uuid: u, oncharacteristicvaluechanged: null,
    writeValueWithResponse: v => appel(6000, 'ecrire', u, enHex(v)),
    async startNotifications() { await appel(6000, 'notifier', u); return this; } };
  const def = (o, k, v) => Object.defineProperty(o, k, { value: v, configurable: true, writable: true });
  def(navigator, 'bluetooth', { async requestDevice(o) {
    const d = JSON.parse(await appel(0, 'chercher', o.filters[0].namePrefix));
    const g = { connected: false,
      async connect() { await appel(20000, 'connecter', d.id); g.connected = true;
        return { getPrimaryService: async () => ({ getCharacteristic: async u => caract(u) }) }; },
      disconnect() { g.connected = false; P.deconnecter(); } };
    return bt = { id: d.id, name: d.name, gatt: g, ongattserverdisconnected: null };
  } });
  def(navigator, 'clipboard', { writeText: async t => P.copier(t) });
  class Voix {
    start() { if (sess && sess !== this) sess.abort(); sess = this; this.id = ++n; this.actif = true; P.voixDemarrer(this.id, this.lang || 'fr-FR'); }
    abort() { if (!this.actif) return; this.actif = false; P.voixArreter(this.id); setTimeout(() => { this.onend && this.onend(); }, 0); }
  }
  def(window, 'SpeechRecognition', Voix); def(window, 'webkitSpeechRecognition', Voix);
  def(window, '__pont', {
    rep(id, ok, v, nom) { const a = att[id]; if (!a) return; delete att[id]; clearTimeout(a[2]); ok ? a[0](v) : a[1](new DOMException(v, nom || 'NetworkError')); },
    notif(u, h) { const c = car[u]; c && c.oncharacteristicvaluechanged && c.oncharacteristicvaluechanged({ target: { value: deHex(h) } }); },
    coupure() { if (!bt || !bt.gatt.connected) return; bt.gatt.connected = false;
      for (const i in att) { clearTimeout(att[i][2]); att[i][1](new DOMException('liaison coupée', 'NetworkError')); delete att[i]; }
      bt.ongattserverdisconnected && bt.ongattserverdisconnected(); },
    voix(id, type, v) { const s = sess; if (!s || s.id !== id || !s.actif) return;
      if (type === 'debut') s.onstart && s.onstart();
      else if (type === 'texte') { const q = v.phrases.map(t => ({ transcript: t })); q.isFinal = v.fini; s.onresult && s.onresult({ results: [q] }); }
      if (type === 'erreur' || (type === 'texte' && v.fini)) { if (type === 'erreur') s.onerror && s.onerror({ error: v });
        if (s.actif) { s.actif = false; s.onend && s.onend(); } } }
  });
})();
