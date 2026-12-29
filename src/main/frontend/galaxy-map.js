/*
 * Zoom and pan for the galaxy map (UC-035 Main Flow step 5). The server draws the map as an
 * <svg> inside this element; this only changes the svg's viewBox: mouse wheel and pinch zoom,
 * drag to pan, and zoomIn() / zoomOut() / fit() for the buttons.
 */
const MIN_SCALE = 1;
const MAX_SCALE = 6;
const SVG_NS = 'http://www.w3.org/2000/svg';
const PLANET_GAP = 18;

class GalaxyMap extends HTMLElement {
  constructor() {
    super();
    this._pointers = new Map();
    this._dragged = false;
    this._full = null;
    this._box = null;
    this._travel = null;
  }

  connectedCallback() {
    this.addEventListener('wheel', (e) => this._onWheel(e), { passive: false });
    this.addEventListener('pointerdown', (e) => this._onDown(e));
    this.addEventListener('pointermove', (e) => this._onMove(e));
    this.addEventListener('pointerup', (e) => this._onUp(e));
    this.addEventListener('pointercancel', (e) => this._onUp(e));
    this.addEventListener('pointerover', (e) => this._pointAt(e.target));
    this.addEventListener('pointerout', (e) => {
      if (!e.relatedTarget || !this.contains(e.relatedTarget) || !e.relatedTarget.closest('.planet')) {
        this._clearLine();
      }
    });
    this.addEventListener('focusin', (e) => this._pointAt(e.target));
    this.addEventListener('focusout', () => this._clearLine());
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

  /**
   * UC-035 steps 11 and 15: badges with the travel time from the selected planet, classes
   * travel-1 … travel-4 for the reach (styles.css), and the labels of the dashed line.
   * data: { selected, planets: { "4": { turns, label } } }, or null to remove them.
   */
  showTravel(data) {
    this._travel = data;
    this._clearLine();
    const svg = this._svg;
    if (!svg) {
      return;
    }
    svg.querySelectorAll('[class*="travel-"]').forEach((el) => {
      [1, 2, 3, 4].forEach((t) => el.classList.remove(`travel-${t}`));
    });
    svg.querySelectorAll('.travel-badge text').forEach((t) => (t.textContent = ''));
    svg.classList.toggle('travel-on', !!data);
    if (!data) {
      return;
    }
    Object.entries(data.planets).forEach(([planet, { turns }]) => {
      const cls = `travel-${turns}`;
      svg.querySelector(`.planet[data-planet="${planet}"]`)?.classList.add(cls);
      svg.querySelector(`[data-name="${planet}"]`)?.classList.add(cls);
      const badge = svg.querySelector(`[data-badge="${planet}"]`);
      if (badge) {
        badge.classList.add(cls);
        badge.querySelector('text').textContent = String(turns);
      }
    });
  }

  _center(planet) {
    const body = this._svg?.querySelector(`.planet[data-planet="${planet}"] .planet-body`);
    return body ? { x: body.cx.baseVal.value, y: body.cy.baseVal.value } : null;
  }

  /** Step 15: a dashed line from the selected planet to the one pointed at, with its travel time. */
  _pointAt(target) {
    if (!this._travel || !target || !target.closest) {
      return;
    }
    const planet = target.closest('.planet[data-planet]')?.getAttribute('data-planet');
    const entry = planet && this._travel.planets[planet];
    const group = this._svg?.querySelector('.travel-line');
    if (!entry || !group || group.dataset.to === planet) {
      return;
    }
    this._clearLine();
    const a = this._center(this._travel.selected);
    const b = this._center(planet);
    if (!a || !b) {
      return;
    }
    const length = Math.hypot(b.x - a.x, b.y - a.y);
    const ux = (b.x - a.x) / length;
    const uy = (b.y - a.y) / length;
    const line = document.createElementNS(SVG_NS, 'line');
    line.setAttribute('class', 'travel-path');
    line.setAttribute('x1', a.x + ux * PLANET_GAP);
    line.setAttribute('y1', a.y + uy * PLANET_GAP);
    line.setAttribute('x2', b.x - ux * PLANET_GAP);
    line.setAttribute('y2', b.y - uy * PLANET_GAP);
    // the label near the planet pointed at, where the eye is: the spot that covers the fewest planets and names
    const label = document.createElementNS(SVG_NS, 'text');
    label.setAttribute('class', 'travel-label');
    label.setAttribute('text-anchor', 'middle');
    label.textContent = entry.label;
    group.append(line, label);
    const size = label.getBBox();
    const w = size.width + 12;
    const h = size.height + 6;
    const full = this._ensureBox() && this._full;
    const obstacles = [...this._svg.querySelectorAll('.planet-body, .planet-name')]
      .filter((el) => el.getClientRects().length)
      .map((el) => el.getBBox());
    const mx = a.x + (b.x - a.x) * 0.6;
    const my = a.y + (b.y - a.y) * 0.6;
    const spots = [
      [b.x, b.y + 38], [b.x, b.y - 38], [b.x + w / 2 + 26, b.y + 28], [b.x - w / 2 - 26, b.y + 28],
      [b.x + w / 2 + 26, b.y - 28], [b.x - w / 2 - 26, b.y - 28], [mx - uy * 24, my + ux * 24], [mx + uy * 24, my - ux * 24],
    ];
    let best = null;
    for (const [cx, cy] of spots) {
      let x = cx - w / 2;
      let y = cy - h / 2;
      if (full) { // keep it on the canvas
        x = Math.min(full.x + full.w - 4 - w, Math.max(full.x + 4, x));
        y = Math.min(full.y + full.h - 4 - h, Math.max(full.y + 4, y));
      }
      const hits = obstacles.filter((o) => x < o.x + o.width && o.x < x + w && y < o.y + o.height && o.y < y + h).length;
      if (!best || hits < best.hits) {
        best = { x, y, hits };
      }
      if (hits === 0) {
        break;
      }
    }
    label.setAttribute('x', best.x + w / 2);
    label.setAttribute('y', best.y + h / 2);
    const box = { x: best.x + 6, y: best.y + 3, width: w - 12, height: h - 6 };
    const rect = document.createElementNS(SVG_NS, 'rect');
    rect.setAttribute('class', 'travel-label-box');
    rect.setAttribute('x', box.x - 6);
    rect.setAttribute('y', box.y - 3);
    rect.setAttribute('width', box.width + 12);
    rect.setAttribute('height', box.height + 6);
    rect.setAttribute('rx', 4);
    group.insertBefore(rect, label);
    group.dataset.to = planet;
  }

  _clearLine() {
    const group = this._svg?.querySelector('.travel-line');
    if (group) {
      group.replaceChildren();
      delete group.dataset.to;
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
