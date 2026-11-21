/** Fit a single line to the panel and allow mouse scrolling only at an overflowing edge. */
export function bindFilterStrip(node: HTMLDivElement) {
    const frame = node.parentElement!;
    let start: { x: number; left: number } | undefined;
    let dragged = false;
    const controller = new AbortController();
    const listeners = { signal: controller.signal };
    function edges() {
        const max = node.scrollWidth - node.clientWidth;
        frame.toggleAttribute('data-left', max > 1 && node.scrollLeft > 1);
        frame.toggleAttribute('data-right', max > 1 && node.scrollLeft < max - 1);
    }
    function fit() {
        if (!node.isConnected || !node.clientWidth) return;
        node.style.removeProperty('--tab-space');
        const overflow = node.scrollWidth - node.clientWidth;
        if (overflow > 1 && node.children.length) {
            const space = 9 - overflow / (2 * node.children.length);
            node.style.setProperty('--tab-space', (space >= 3 ? Math.floor(space) : 6) + 'px');
        }
        node.style.overflowX = node.scrollWidth - node.clientWidth > 1 ? 'auto' : 'hidden';
        const active = node.querySelector<HTMLElement>('[aria-pressed="true"]');
        if (active && node.scrollWidth > node.clientWidth + 1) {
            const edge = node.getBoundingClientRect(),
                pos = active.getBoundingClientRect();
            if (pos.right > edge.right) node.scrollLeft += pos.right - edge.right;
            else if (pos.left < edge.left) node.scrollLeft += pos.left - edge.left;
        }
        edges();
    }
    node.addEventListener('scroll', edges, listeners);
    node.addEventListener(
        'wheel',
        (event) => {
            if (event.ctrlKey || event.shiftKey || event.deltaX || node.scrollWidth <= node.clientWidth + 1)
                return;
            const before = node.scrollLeft;
            const unit = event.deltaMode === 1 ? 16 : event.deltaMode === 2 ? node.clientWidth : 1;
            node.scrollLeft += event.deltaY * unit;
            if (node.scrollLeft !== before) event.preventDefault();
        },
        { ...listeners, passive: false },
    );
    node.addEventListener(
        'pointerdown',
        (event) => {
            dragged = false;
            if (
                event.pointerType === 'mouse' &&
                event.button === 0 &&
                node.scrollWidth > node.clientWidth + 1
            )
                start = { x: event.clientX, left: node.scrollLeft };
        },
        listeners,
    );
    node.addEventListener(
        'pointermove',
        (event) => {
            if (!start || event.buttons !== 1) return;
            const delta = event.clientX - start.x;
            if (!dragged && Math.abs(delta) < 5) return;
            if (!dragged) node.setPointerCapture(event.pointerId);
            dragged = true;
            node.scrollLeft = start.left - delta;
        },
        listeners,
    );
    const end = () => {
        start = undefined;
    };
    node.addEventListener('pointerup', end, listeners);
    node.addEventListener('pointercancel', end, listeners);
    node.addEventListener('lostpointercapture', end, listeners);
    node.addEventListener(
        'pointerleave',
        () => {
            if (!dragged) end();
        },
        listeners,
    );
    node.addEventListener(
        'click',
        (event) => {
            if (dragged && event.detail) {
                event.preventDefault();
                event.stopPropagation();
            }
            dragged = false;
        },
        { ...listeners, capture: true },
    );
    fit();
    const observer = typeof ResizeObserver === 'undefined' ? undefined : new ResizeObserver(fit);
    observer?.observe(node);
    void document.fonts?.ready.then(() => {
        if (!controller.signal.aborted) fit();
    });
    return () => {
        controller.abort();
        observer?.disconnect();
    };
}
