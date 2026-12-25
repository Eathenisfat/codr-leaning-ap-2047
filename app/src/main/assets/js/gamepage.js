// The page's half of a game (tools/raylib/game.js is the worker's): the canvas, fingers and sound.
// Tells the app what the game says through CodrHost.game: "open 800 450 title", "key 262", "close".
const GamePage = (() => {
  let canvas = null, worker = null, size = [1, 1], audio = null, at = 0;

  function fit() {
    if (!canvas) return;
    const k = Math.min(innerWidth / size[0], innerHeight / size[1]);
    canvas.style.width = size[0] * k + "px";
    canvas.style.height = size[1] * k + "px";
  }
  addEventListener("resize", fit);

  const point = (type) => (e) => {
    if (!worker) return;
    e.preventDefault();
    if (type === 0) canvas.setPointerCapture(e.pointerId);
    if (type === 1 && e.pointerType === "mouse" && !e.buttons) return;
    const r = canvas.getBoundingClientRect();
    worker.postMessage({ event: [type, e.pointerId, (e.clientX - r.left) / r.width * size[0], (e.clientY - r.top) / r.height * size[1]] });
  };

  return {
    /** A new canvas for this worker's game; hand the result over to it. */
    canvas(to) {
      this.over();
      worker = to;
      canvas = document.createElement("canvas");
      canvas.style.cssText = "position:fixed;inset:0;margin:auto;touch-action:none;visibility:hidden";
      document.body.style.cssText = "margin:0;background:#000;overflow:hidden";
      canvas.onpointerdown = point(0); canvas.onpointermove = point(1);
      canvas.onpointerup = canvas.onpointercancel = point(2);
      document.body.append(canvas);
      return canvas.transferControlToOffscreen();
    },
    /** True when this message of the worker was about its game. */
    hear(m) {
      if (m.sound) {
        audio ??= new AudioContext({ sampleRate: 44100 });
        if (audio.state === "suspended") audio.resume();
        const n = m.sound.length / 2, b = audio.createBuffer(2, n, 44100);
        for (let c = 0; c < 2; c++) { const to = b.getChannelData(c); for (let i = 0; i < n; i++) to[i] = m.sound[i * 2 + c]; }
        const s = audio.createBufferSource();
        s.buffer = b;
        s.connect(audio.destination);
        if (at < audio.currentTime) at = audio.currentTime + 0.02;
        s.start(at);
        at += n / 44100;
        return true;
      }
      if (m.game === undefined) return false;
      if (m.game.startsWith("open ")) {
        const [, w, h] = m.game.split(" ");
        size = [+w > 0 ? +w : 800, +h > 0 ? +h : 450];
        fit();
        canvas.style.visibility = "visible";
      }
      window.CodrHost.game?.(m.game);
      return true;
    },
    over() { canvas?.remove(); canvas = worker = null; },
    event(...e) { worker?.postMessage({ event: e }); },
  };
})();
