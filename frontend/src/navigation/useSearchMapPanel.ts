import { useEffect, useRef, useState, type MouseEvent, type PointerEvent, type TransitionEvent } from 'react';

const DURATION = 280;
const clamp = (value: number) => Math.max(0, Math.min(1, value));
const mobile = () => document.documentElement.dataset.layout === 'mobile';
interface Swipe {
    id: number;
    x: number;
    y: number;
    expand: boolean;
    returnExpanded: boolean;
    progress?: number;
}
function canStart(target: EventTarget | null, expand: boolean) {
    if (!mobile()) return false;
    if (!expand) return true;
    const element = target as Element | null;
    if (element?.closest?.('#search-map-toggle')) return true;
    return (
        window.scrollY <= 0 &&
        !element?.closest?.(
            'input, textarea, select, a, label, button, [contenteditable], .search-modes, .sg-date__shortcuts',
        )
    );
}

export function useSearchMapPanel() {
    const [expanded, setExpanded] = useState(false);
    const [active, setActive] = useState(false);
    const page = useRef<HTMLElement>(null);
    const sheet = useRef<HTMLDivElement>(null);
    const handle = useRef<HTMLButtonElement>(null);
    const strip = useRef<HTMLButtonElement>(null);
    const targetExpanded = useRef(false);
    const isActive = useRef(false);
    const wasExpanded = useRef(false);
    const progress = useRef(0);
    const distance = useRef(500);
    const dragging = useRef(false);
    const pointer = useRef<Swipe | null>(null);
    const frame = useRef<number | null>(null);
    const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

    function stopMotion() {
        if (frame.current !== null) cancelAnimationFrame(frame.current);
        if (timer.current !== null) clearTimeout(timer.current);
        frame.current = null;
        timer.current = null;
    }
    function setDragging(value: boolean) {
        dragging.current = value;
        page.current?.toggleAttribute('data-map-dragging', value);
    }
    function writeProgress(value: number) {
        progress.current = clamp(value);
        page.current?.style.setProperty('--search-map-progress', String(progress.current));
    }
    function visualProgress() {
        if (!isActive.current || !sheet.current) return progress.current;
        const transform = window.getComputedStyle(sheet.current).transform;
        const values = /^matrix(3d)?\((.+)\)$/.exec(transform);
        if (!values) return progress.current;
        const parts = values[2].split(',').map(Number);
        return clamp(parts[values[1] ? 13 : 5] / distance.current);
    }
    function measure(current = progress.current) {
        const root = page.current;
        if (!root) return;
        const map = root.querySelector('.search-map')?.getBoundingClientRect();
        const panel = sheet.current?.getBoundingClientRect();
        const panelTop =
            panel && panel.height > 0 ? panel.top - (isActive.current ? current * distance.current : 0) : 220;
        const height = map?.height || 244;
        distance.current = Math.max(160, window.innerHeight - panelTop);
        root.style.setProperty('--search-map-top-start', `${map?.top ?? 0}px`);
        root.style.setProperty('--search-map-height-start', `${height}px`);
        root.style.setProperty('--search-map-grow', `${window.innerHeight - height}px`);
        root.style.setProperty('--search-sheet-distance', `${distance.current}px`);
        root.style.setProperty('--search-map-duration', `${DURATION}ms`);
    }
    function activate() {
        isActive.current = true;
        setActive(true);
    }
    function finishMotion() {
        if (dragging.current) return;
        stopMotion();
        if (!targetExpanded.current) {
            isActive.current = false;
            setActive(false);
        }
    }
    function animate(expand: boolean) {
        if (!mobile()) {
            reset();
            return;
        }
        if (!isActive.current && !expand) return;
        const current = visualProgress();
        stopMotion();
        measure(current);
        writeProgress(current);
        activate();
        setDragging(false);
        targetExpanded.current = expand;
        setExpanded(expand);
        const next = expand ? 1 : 0;
        if (current === next || matchMedia('(prefers-reduced-motion: reduce)').matches) {
            writeProgress(next);
            finishMotion();
            return;
        }
        frame.current = requestAnimationFrame(() => {
            frame.current = null;
            // Commit the initial geometry before changing the transition target.
            page.current?.getBoundingClientRect();
            writeProgress(next);
            timer.current = setTimeout(finishMotion, DURATION + 80);
        });
    }
    function reset() {
        stopMotion();
        setDragging(false);
        pointer.current = null;
        targetExpanded.current = false;
        isActive.current = false;
        writeProgress(0);
        setExpanded(false);
        setActive(false);
    }
    function move(swipe: Swipe, x: number, y: number) {
        const dy = y - swipe.y;
        if (swipe.progress === undefined) {
            if (Math.abs(dy) <= Math.abs(x - swipe.x) || (swipe.expand ? dy <= 2 : dy >= -2)) return false;
            const current = visualProgress();
            stopMotion();
            measure(current);
            swipe.progress = current;
            activate();
            setDragging(true);
        }
        writeProgress(swipe.progress + dy / distance.current);
        return true;
    }
    function end(swipe: Swipe, x: number, y: number, cancelled = false) {
        if (!mobile()) {
            reset();
            return;
        }
        const dy = y - swipe.y;
        const commit =
            !cancelled && Math.abs(dy) > Math.abs(x - swipe.x) && (swipe.expand ? dy >= 48 : dy <= -48);
        if (commit || swipe.progress !== undefined) animate(commit ? swipe.expand : swipe.returnExpanded);
    }
    function start(id: number, x: number, y: number, expand: boolean): Swipe {
        return { id, x, y, expand, returnExpanded: targetExpanded.current };
    }
    function pointerDown(event: PointerEvent<HTMLElement>, expand: boolean) {
        if (
            event.pointerType === 'touch' ||
            event.button !== 0 ||
            event.isPrimary === false ||
            !canStart(event.target, expand)
        )
            return;
        pointer.current = start(event.pointerId, event.clientX, event.clientY, expand);
        event.currentTarget.setPointerCapture?.(event.pointerId);
    }
    function pointerMove(event: PointerEvent<HTMLElement>) {
        if (pointer.current?.id === event.pointerId) move(pointer.current, event.clientX, event.clientY);
    }
    function pointerUp(event: PointerEvent<HTMLElement>) {
        const swipe = pointer.current;
        pointer.current = null;
        if (swipe?.id === event.pointerId) end(swipe, event.clientX, event.clientY);
    }
    function pointerCancel() {
        const swipe = pointer.current;
        pointer.current = null;
        if (swipe?.progress !== undefined) animate(swipe.returnExpanded);
    }

    useEffect(() => {
        function bind(element: HTMLElement | null, expand: boolean) {
            if (!element) return () => {};
            let swipe: Swipe | null = null;
            const cancel = () => {
                if (swipe?.progress !== undefined) animate(swipe.returnExpanded);
                swipe = null;
            };
            const begin = (event: TouchEvent) => {
                if (event.touches.length !== 1 || !canStart(event.target, expand)) {
                    cancel();
                    return;
                }
                const touch = event.touches[0];
                swipe = start(touch.identifier, touch.clientX, touch.clientY, expand);
            };
            const update = (event: TouchEvent) => {
                if (event.touches.length !== 1) {
                    cancel();
                    return;
                }
                if (!swipe) return;
                const touch = event.touches[0];
                if (move(swipe, touch.clientX, touch.clientY) && event.cancelable) event.preventDefault();
            };
            const finish = (event: TouchEvent) => {
                const origin = swipe;
                swipe = null;
                const touch = Array.from(event.changedTouches).find((item) => item.identifier === origin?.id);
                if (origin && touch) end(origin, touch.clientX, touch.clientY);
            };
            element.addEventListener('touchstart', begin, { passive: true });
            element.addEventListener('touchmove', update, { passive: false });
            element.addEventListener('touchend', finish);
            element.addEventListener('touchcancel', cancel);
            return () => {
                element.removeEventListener('touchstart', begin);
                element.removeEventListener('touchmove', update);
                element.removeEventListener('touchend', finish);
                element.removeEventListener('touchcancel', cancel);
            };
        }
        const removeSheet = bind(sheet.current, true);
        const removeStrip = bind(strip.current, false);
        return () => {
            removeSheet();
            removeStrip();
            stopMotion();
        };
    }, []);
    useEffect(() => {
        if (expanded) strip.current?.focus({ preventScroll: true });
        else if (wasExpanded.current && mobile()) handle.current?.focus({ preventScroll: true });
        wasExpanded.current = expanded;
    }, [expanded]);
    useEffect(() => {
        if (!active) return;
        const escape = (event: KeyboardEvent) => {
            if (event.key === 'Escape') animate(false);
        };
        const resize = () => {
            measure(visualProgress());
            if (!dragging.current) {
                if (timer.current !== null) clearTimeout(timer.current);
                timer.current = setTimeout(finishMotion, DURATION + 80);
            }
        };
        window.addEventListener('keydown', escape);
        window.addEventListener('resize', resize);
        return () => {
            window.removeEventListener('keydown', escape);
            window.removeEventListener('resize', resize);
        };
    }, [active]);
    return {
        expanded,
        active,
        page,
        sheet,
        handle,
        strip,
        reset,
        pointerDown,
        pointerMove,
        pointerUp,
        pointerCancel,
        close: () => animate(false),
        activateHandle: (event: MouseEvent<HTMLButtonElement>) => {
            if (event.detail === 0) animate(true);
        },
        transitionEnd: (event: TransitionEvent<HTMLElement>) => {
            if (event.target === sheet.current && event.propertyName === 'transform') finishMotion();
        },
    };
}
