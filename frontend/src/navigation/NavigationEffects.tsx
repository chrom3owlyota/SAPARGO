import { useEffect, useLayoutEffect } from 'react';
import { useLocation, useNavigationType } from 'react-router';
import { useSession } from '../session';
import { usePageTitle } from './pageTitle';
import { useSearchReturn } from './searchReturn';

// A lazy route or a paginated list may initially be too short for the saved position.
function whenContentFits(restore: () => boolean) {
    const changes = new window.MutationObserver(schedule);
    const size = window.ResizeObserver && new window.ResizeObserver(schedule);
    const root = document.getElementById('sg-main') || document.body;
    const interrupt = ['wheel', 'touchstart', 'pointerdown', 'keydown'] as const;
    let frame = 0;
    let observing = false;
    function stop() {
        window.cancelAnimationFrame(frame);
        changes.disconnect();
        size?.disconnect();
        for (const type of interrupt) window.removeEventListener(type, stop, true);
    }
    function schedule() {
        if (frame) return;
        frame = window.requestAnimationFrame(() => {
            frame = 0;
            if (restore()) stop();
            else if (!observing) {
                observing = true;
                changes.observe(root, { childList: true, subtree: true });
                size?.observe(root);
            }
        });
    }

    for (const type of interrupt) window.addEventListener(type, stop, { capture: true, passive: true });
    schedule();
    return stop;
}

function scrollToPosition(top: number) {
    const target = Math.max(0, top);
    if (Math.abs(window.scrollY - target) > 1) window.scrollTo({ top: target, behavior: 'instant' });
    return Math.abs(window.scrollY - target) <= 1;
}

const positions = new Map<string, number>();
const pagePositions = new Map<string, number>();
const active = { key: '', path: '' };

function remember() {
    if (!active.key) return;
    positions.set(active.key, window.scrollY);
    pagePositions.set(active.path, window.scrollY);
}

export function NavigationEffects() {
    const location = useLocation();
    const type = useNavigationType();
    const { account } = useSession();
    const { restoredScroll } = useSearchReturn();
    const accountId = account?.id;
    const query = new URLSearchParams(location.search).toString();
    const path = location.pathname + (query ? '?' + query : '');
    const chat = location.state?.chatListPosition;
    const chatPosition =
        chat &&
        accountId &&
        chat.accountId === accountId &&
        chat.list === path &&
        document.documentElement.dataset.layout === 'mobile' &&
        typeof chat.anchor === 'string' &&
        Number.isFinite(chat.offset) &&
        Number.isFinite(chat.top)
            ? chat
            : null;
    const returned = restoredScroll ?? location.state?.searchReturnScroll;
    const returnToPage = location.state?.restoreScroll === true;
    useLayoutEffect(() => {
        active.key = location.key;
        active.path = path;
    }, [location.key, path]);
    useEffect(() => {
        const listener = () => remember();
        window.addEventListener('scroll', listener, { passive: true });
        return () => window.removeEventListener('scroll', listener);
    }, []);
    useEffect(() => {
        const saved =
            type === 'POP' ? positions.get(location.key) : returnToPage ? pagePositions.get(path) : 0;
        const stop = whenContentFits(() => {
            if (Number.isFinite(returned)) return scrollToPosition(returned);
            if (chatPosition) {
                const row = document.getElementById(chatPosition.anchor);
                if (!row) {
                    scrollToPosition(chatPosition.top);
                    return false;
                }
                const top = window.scrollY + row.getBoundingClientRect().top - chatPosition.offset;
                return scrollToPosition(top);
            }
            if (location.hash) {
                let id: string;
                try {
                    id = decodeURIComponent(location.hash.slice(1));
                } catch {
                    return true;
                }
                const target = document.getElementById(id);
                if (!target) return false;
                if (target instanceof window.HTMLDetailsElement) target.open = true;
                for (let ancestor = target.parentElement; ancestor; ancestor = ancestor.parentElement) {
                    if (ancestor instanceof window.HTMLDetailsElement) ancestor.open = true;
                }
                target.scrollIntoView({ block: 'start' });
                return true;
            }
            return scrollToPosition(saved || 0);
        });
        return stop;
    }, [location.key, location.hash, type, returned, chatPosition, returnToPage, path]);
    usePageTitle();
    return null;
}
