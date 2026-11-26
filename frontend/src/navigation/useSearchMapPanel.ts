import { useEffect, useRef, useState, type MouseEvent, type PointerEvent, type TransitionEvent } from 'react';

const DURATION = 280;
const GESTURE_IDLE = 2000;
const clamp = (value: number) => (Number.isFinite(value) ? Math.max(0, Math.min(1, value)) : 0);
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
    const touch = useRef<Swipe | null>(null);
    const capture = useRef<HTMLElement | null>(null);
    const frame = useRef<number | null>(null);
    const timer = useRef<ReturnType<typeof setTimeout> | null>(null);
    const gestureTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
    const motionVersion = useRef(0);

    function stopMotion() {
        motionVersion.current++;
        if (frame.current !== null) cancelAnimationFrame(frame.current);
        if (timer.current !== null) clearTimeout(timer.current);
        frame.current = null;
        timer.current = null;
    }
    function setDragging(value: boolean) {
        dragging.current = value;
        page.current?.toggleAttribute('data-map-dragging', value);
    }
    function clearGestures() {
        const swipe = pointer.current ?? touch.current;
        const pointerId = pointer.current?.id;
        const captured = capture.current;
        pointer.current = null;
        touch.current = null;
        capture.current = null;
        if (gestureTimer.current !== null) clearTimeout(gestureTimer.current);
        gestureTimer.current = null;
        // Clear ownership before release, which can synchronously emit lostpointercapture.
        if (pointerId !== undefined && captured?.hasPointerCapture?.(pointerId)) {
            try {
                captured.releasePointerCapture(pointerId);
            } catch {
                /* Capture may already be lost. */
            }
        }
        return swipe;
    }
    function watchGesture(swipe: Swipe) {
        if (gestureTimer.current !== null) clearTimeout(gestureTimer.current);
        gestureTimer.current = setTimeout(() => {
            if (pointer.current === swipe || touch.current === swipe) cancelGesture();
        }, GESTURE_IDLE);
    }
    function cancelGesture() {
        const swipe = clearGestures();
        if (swipe?.progress !== undefined || dragging.current)
            animate(swipe?.returnExpanded ?? targetExpanded.current);
    }
    function settleImmediately(expand: boolean) {
        clearGestures();
        stopMotion();
        const next = expand && mobile();
        targetExpanded.current = next;
        setDragging(true);
        writeProgress(next ? 1 : 0);
        page.current?.getBoundingClientRect();
        setDragging(false);
        isActive.current = next;
        setExpanded(next);
        setActive(next);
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
    function finishMotion(version = motionVersion.current) {
        if (version !== motionVersion.current || dragging.current) return;
        stopMotion();
        // Every completion writes an endpoint; a stale frame must never leave a partial overlay.
        setDragging(true);
        writeProgress(targetExpanded.current ? 1 : 0);
        page.current?.getBoundingClientRect();
        setDragging(false);
        isActive.current = targetExpanded.current;
        setActive(targetExpanded.current);
    }
    function animate(expand: boolean) {
        if (!mobile()) {
            reset();
            return;
        }
        if (!isActive.current && !expand) return;
        const current = visualProgress();
        clearGestures();
        stopMotion();
        measure(current);
        writeProgress(current);
        activate();
        setDragging(false);
        targetExpanded.current = expand;
        setExpanded(expand);
        const next = expand ? 1 : 0;
        const version = motionVersion.current;
        if (current === next || matchMedia('(prefers-reduced-motion: reduce)').matches) {
            writeProgress(next);
            finishMotion(version);
            return;
        }
        // Arm the fallback before rAF: a lost/paused frame must also recover.
        timer.current = setTimeout(() => finishMotion(version), DURATION + 80);
        frame.current = requestAnimationFrame(() => {
            if (version !== motionVersion.current || dragging.current) return;
            frame.current = null;
            // Commit the initial geometry before changing the transition target.
            page.current?.getBoundingClientRect();
            writeProgress(next);
        });
    }
    function reset() {
        clearGestures();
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
        watchGesture(swipe);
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
        cancelGesture();
        pointer.current = start(event.pointerId, event.clientX, event.clientY, expand);
        try {
            event.currentTarget.setPointerCapture?.(event.pointerId);
            capture.current = event.currentTarget;
        } catch {
            /* Window-level completion still works without capture. */
        }
    }
    function pointerMove(event: PointerEvent<HTMLElement>) {
        if (pointer.current?.id !== event.pointerId) return;
        if (event.buttons === 0) {
            cancelGesture();
            return;
        }
        move(pointer.current, event.clientX, event.clientY);
    }
    function pointerUp(event: { pointerId: number; clientX: number; clientY: number }) {
        const swipe = pointer.current;
        if (swipe?.id !== event.pointerId) return;
        clearGestures();
        end(swipe, event.clientX, event.clientY);
    }
    function pointerCancel(event?: { pointerId: number }) {
        if (pointer.current && (!event || pointer.current.id === event.pointerId)) cancelGesture();
    }

    useEffect(() => {
        function bind(element: HTMLElement | null, expand: boolean) {
            if (!element) return () => {};
            const begin = (event: TouchEvent) => {
                cancelGesture();
                if (event.touches.length !== 1 || !canStart(event.target, expand)) return;
                const point = event.touches[0];
                touch.current = start(point.identifier, point.clientX, point.clientY, expand);
            };
            const update = (event: TouchEvent) => {
                if (event.touches.length !== 1) {
                    cancelGesture();
                    return;
                }
                const swipe = touch.current;
                if (!swipe) return;
                const point = event.touches[0];
                if (point.identifier !== swipe.id) {
                    cancelGesture();
                    return;
                }
                if (move(swipe, point.clientX, point.clientY) && event.cancelable) event.preventDefault();
            };
            element.addEventListener('touchstart', begin, { passive: true });
            element.addEventListener('touchmove', update, { passive: false });
            return () => {
                element.removeEventListener('touchstart', begin);
                element.removeEventListener('touchmove', update);
            };
        }
        const finishTouch = (event: TouchEvent) => {
            const swipe = touch.current;
            if (!swipe) return;
            const point = Array.from(event.changedTouches ?? []).find((item) => item.identifier === swipe.id);
            if (point) {
                clearGestures();
                end(swipe, point.clientX, point.clientY);
            } else if (!Array.from(event.touches ?? []).some((item) => item.identifier === swipe.id)) {
                cancelGesture();
            }
        };
        const cancelTouch = () => {
            if (touch.current) cancelGesture();
        };
        const multipleTouches = (event: TouchEvent) => {
            if (event.touches.length > 1) cancelGesture();
        };
        const mouseReleased = (event: { clientX: number; clientY: number }) => {
            if (pointer.current)
                pointerUp({ pointerId: pointer.current.id, clientX: event.clientX, clientY: event.clientY });
        };
        const checkButtons = (event: { pointerId: number; buttons: number }) => {
            if (pointer.current?.id === event.pointerId && event.buttons === 0) cancelGesture();
        };
        const recover = () => {
            const origin = pointer.current ?? touch.current;
            settleImmediately(origin?.returnExpanded ?? targetExpanded.current);
        };
        const visibility = () => {
            if (document.visibilityState !== 'visible') recover();
            else if (isActive.current) {
                measure(visualProgress());
                settleImmediately(targetExpanded.current);
            }
        };
        const resize = () => {
            if (!isActive.current && !dragging.current) return;
            const origin = pointer.current ?? touch.current;
            measure(visualProgress());
            settleImmediately(origin?.returnExpanded ?? targetExpanded.current);
        };
        const removeSheet = bind(sheet.current, true);
        const removeStrip = bind(strip.current, false);
        // Capture completion outside the sheet, including browser capture loss.
        window.addEventListener('touchstart', multipleTouches, { capture: true, passive: true });
        window.addEventListener('touchend', finishTouch, true);
        window.addEventListener('touchcancel', cancelTouch, true);
        window.addEventListener('pointerup', pointerUp, true);
        window.addEventListener('pointercancel', pointerCancel, true);
        window.addEventListener('lostpointercapture', pointerCancel, true);
        window.addEventListener('pointermove', checkButtons, true);
        window.addEventListener('mouseup', mouseReleased, true);
        window.addEventListener('blur', recover);
        window.addEventListener('pagehide', recover);
        window.addEventListener('resize', resize);
        document.addEventListener('visibilitychange', visibility);
        return () => {
            removeSheet();
            removeStrip();
            window.removeEventListener('touchstart', multipleTouches, true);
            window.removeEventListener('touchend', finishTouch, true);
            window.removeEventListener('touchcancel', cancelTouch, true);
            window.removeEventListener('pointerup', pointerUp, true);
            window.removeEventListener('pointercancel', pointerCancel, true);
            window.removeEventListener('lostpointercapture', pointerCancel, true);
            window.removeEventListener('pointermove', checkButtons, true);
            window.removeEventListener('mouseup', mouseReleased, true);
            window.removeEventListener('blur', recover);
            window.removeEventListener('pagehide', recover);
            window.removeEventListener('resize', resize);
            document.removeEventListener('visibilitychange', visibility);
            clearGestures();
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
        window.addEventListener('keydown', escape);
        return () => {
            window.removeEventListener('keydown', escape);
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
        open: () => animate(true),
        activateHandle: (event: MouseEvent<HTMLButtonElement>) => {
            if (event.detail === 0) animate(true);
        },
        transitionEnd: (event: TransitionEvent<HTMLElement>) => {
            if (event.target !== sheet.current || event.propertyName !== 'transform' || dragging.current)
                return;
            const next = targetExpanded.current ? 1 : 0;
            // Ignore an old transitionend while a newer rAF/transition is still pending.
            if (Math.abs(progress.current - next) <= 0.001 && Math.abs(visualProgress() - next) <= 0.001)
                finishMotion();
        },
    };
}
