import { useLayoutEffect } from 'react';

export function PageScrolling() {
    useLayoutEffect(() => {
        const root = document.documentElement;
        const header = document.querySelector<HTMLElement>('.sg-header');
        const bottom = document.querySelector<HTMLElement>('.sg-bottom-nav');
        const viewport = window.visualViewport;
        const updateKeyboard = () => {
            const focused = document.activeElement;
            const editing = focused instanceof HTMLInputElement || focused instanceof HTMLTextAreaElement;
            const keyboard =
                editing &&
                (matchMedia('(pointer: coarse)').matches ||
                    (!!viewport && viewport.scale === 1 && window.innerHeight - viewport.height > 150));
            root.dataset.scrollKeyboard = String(keyboard);
        };
        const clearKeyboard = () => {
            root.dataset.scrollKeyboard = 'false';
        };
        const update = () => {
            root.style.setProperty('--sg-scroll-header', `${header?.getBoundingClientRect().height || 0}px`);
            root.style.setProperty('--sg-scroll-bottom', `${bottom?.getBoundingClientRect().height || 0}px`);
        };
        const observer = new ResizeObserver(update);
        if (header) observer.observe(header);
        if (bottom) observer.observe(bottom);
        root.dataset.scrollSections = 'true';
        viewport?.addEventListener('resize', updateKeyboard);
        document.addEventListener('focusin', updateKeyboard);
        document.addEventListener('focusout', clearKeyboard);
        update();
        return () => {
            observer.disconnect();
            delete root.dataset.scrollSections;
            delete root.dataset.scrollKeyboard;
            viewport?.removeEventListener('resize', updateKeyboard);
            document.removeEventListener('focusin', updateKeyboard);
            document.removeEventListener('focusout', clearKeyboard);
            root.style.removeProperty('--sg-scroll-header');
            root.style.removeProperty('--sg-scroll-bottom');
        };
    }, []);
    return null;
}
