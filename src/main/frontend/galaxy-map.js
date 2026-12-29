/*
 * Zoom and pan for the galaxy map (UC-035 Main Flow step 5). The server draws the map as an
 * <svg> inside this element; this only changes the svg's viewBox: mouse wheel and pinch zoom,
 * drag to pan, and zoomIn() / zoomOut() / fit() for the buttons.
 */
const MIN_SCALE = 1;
const MAX_SCALE = 6;

class GalaxyMap extends HTMLElement {
  constructor() {
    super();
    this._pointers = new Map();
    this._dragged = false;
    this._full = null;
    this._box = null;
  }

  connectedCallback() {
    this.addEventListener('wheel', (e) => this._onWheel(e), { passive: false });
    this.addEventListener('pointerdown', (e) => this._onDown(e));
    this.addEventListener('pointermove', (e) => this._onMove(e));
    this.addEventListener('pointerup', (e) => this._onUp(e));
    this.addEventListener('pointercancel', (e) => this._onUp(e));
    this.addEventListener('keydown', (e) => {
      const planet = e.target.closest && e.target.closest('[data-planet]');
      if (planet && (e.key === 'Enter' || e.key === ' ')) {
        e.preventDefault();
        planet.dispatchEvent(new MouseEvent('click', { bubbles: true }));
      }
    });
  }

  /** The svg, read again each time: the server replaces it when the map changes. */
  get _svg() {
    return this.querySelector('svg');
  }

  _ensureBox() {
    const svg = this._svg;
    if (!svg) {
      return null;
    }
    const vb = svg.viewBox.baseVal;
    if (!this._full || svg !== this._svgSeen) {
      this._svgSeen = svg;
      this._full = this._full || { x: vb.x, y: vb.y, w: vb.width, h: vb.height };
      this._box = this._box || { ...this._full };
      this._apply();
    }
    return this._box;
  }

  _apply() {
    const svg = this._svg;
    if (svg && this._box) {
      const b = this._box;
      svg.setAttribute('viewBox', `${b.x} ${b.y} ${b.w} ${b.h}`);
      this.toggleAttribute('zoomed', b.w < this._full.w - 0.5);
    }
  }

  _clamp() {
    const f = this._full;
    const b = this._box;
    b.w = Math.min(f.w, Math.max(f.w / MAX_SCALE, b.w));
    b.h = b.w * (f.h / f.w);
    b.x = Math.min(f.x + f.w - b.w, Math.max(f.x, b.x));
    b.y = Math.min(f.y + f.h - b.h, Math.max(f.y, b.y));
  }

  /** Zooms by factor (> 1 zooms in) keeping the map point under (clientX, clientY) in place. */
  _zoom(factor, clientX, clientY) {
    const b = this._ensureBox();
    if (!b) {
      return;
    }
    const rect = this._svg.getBoundingClientRect();
    const px = clientX === undefined ? 0.5 : (clientX - rect.left) / rect.width;
    const py = clientY === undefined ? 0.5 : (clientY - rect.top) / rect.height;
    const mx = b.x + px * b.w;
    const my = b.y + py * b.h;
    const w = Math.min(this._full.w, Math.max(this._full.w / MAX_SCALE, b.w / factor));
    const scale = w / b.w;
    b.w = w;
    b.x = mx - (mx - b.x) * scale;
    b.y = my - (my - b.y) * scale;
    this._clamp();
    this._apply();
  }

  zoomIn() {
    this._zoom(1.5);
  }

  zoomOut() {
    this._zoom(1 / 1.5);
  }

  /** Marks the planet whose details are shown; null clears the mark. */
  markSelected(planet) {
    this.querySelectorAll('.planet.selected').forEach((g) => g.classList.remove('selected'));
    if (planet != null) {
      this.querySelector(`.planet[data-planet="${planet}"]`)?.classList.add('selected');
    }
  }

  fit() {
    if (this._ensureBox()) {
      this._box = { ...this._full };
      this._apply();
    }
  }

  _onWheel(e) {
    if (!this._ensureBox()) {
      return;
    }
    e.preventDefault();
    this._zoom(e.deltaY < 0 ? 1.2 : 1 / 1.2, e.clientX, e.clientY);
  }

  _onDown(e) {
    if (!this._ensureBox()) {
      return;
    }
    this._pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    if (this._pointers.size === 1) {
      this._dragged = false;
      this._start = { x: e.clientX, y: e.clientY };
    }
    if (this._pointers.size === 2) {
      this._pinch = this._distance();
    }
  }

  _onMove(e) {
    const last = this._pointers.get(e.pointerId);
    if (!last || !this._box) {
      return;
    }
    if (this._pointers.size === 2) {
      this._pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
      const distance = this._distance();
      if (this._pinch) {
        const [a, b] = [...this._pointers.values()];
        this._zoom(distance / this._pinch, (a.x + b.x) / 2, (a.y + b.y) / 2);
      }
      this._pinch = distance;
      this._dragged = true;
      return;
    }
    if (!this._dragged && Math.hypot(e.clientX - this._start.x, e.clientY - this._start.y) < 4) {
      return; // still a click
    }
    if (!this._dragged) {
      this._dragged = true;
      this.setPointerCapture(e.pointerId);
    }
    const rect = this._svg.getBoundingClientRect();
    this._box.x -= ((e.clientX - last.x) / rect.width) * this._box.w;
    this._box.y -= ((e.clientY - last.y) / rect.height) * this._box.h;
    this._pointers.set(e.pointerId, { x: e.clientX, y: e.clientY });
    this._clamp();
    this._apply();
  }

  _onUp(e) {
    this._pointers.delete(e.pointerId);
    if (this._pointers.size < 2) {
      this._pinch = null;
    }
    if (this._pointers.size === 0 && this._dragged) {
      // the click that ends a drag must not open a planet
      setTimeout(() => {
        this._dragged = false;
      }, 0);
    }
  }

  _distance() {
    const [a, b] = [...this._pointers.values()];
    return Math.hypot(a.x - b.x, a.y - b.y);
  }
}

if (!customElements.get('aoe-galaxy-map')) {
  customElements.define('aoe-galaxy-map', GalaxyMap);
}
