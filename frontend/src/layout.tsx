import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import { save, saved } from './i18n';
import type { Layout } from './types';

function readLayout(): Layout {
    const value = saved('sapargo.layout', 'auto');
    return value === 'mobile' || value === 'desktop' ? value : 'auto';
}
const LayoutContext = createContext<{ choice: Layout; setChoice: (value: Layout) => void } | null>(null);
export function LayoutProvider({ children }: { children: ReactNode }) {
    const [choice, update] = useState(readLayout);
    useEffect(() => {
        const media = matchMedia('(max-width: 767px)');
        const apply = () => {
            document.documentElement.dataset.layoutChoice = choice;
            document.documentElement.dataset.layout =
                choice === 'auto' ? (media.matches ? 'mobile' : 'desktop') : choice;
            document
                .querySelector('meta[name="viewport"]')
                ?.setAttribute(
                    'content',
                    choice === 'desktop' && Math.min(screen.width, screen.height) < 768
                        ? 'width=1200'
                        : 'width=device-width, initial-scale=1',
                );
        };
        apply();
        media.addEventListener('change', apply);
        return () => media.removeEventListener('change', apply);
    }, [choice]);
    useEffect(() => {
        const sync = (event: StorageEvent) => {
            if (event.key === 'sapargo.layout') update(readLayout());
        };
        window.addEventListener('storage', sync);
        return () => window.removeEventListener('storage', sync);
    }, []);
    return (
        <LayoutContext
            value={{
                choice,
                setChoice(value) {
                    update(value);
                    save('sapargo.layout', value);
                },
            }}
        >
            {children}
        </LayoutContext>
    );
}
export function useLayout() {
    const value = useContext(LayoutContext);
    if (!value) throw new Error('LayoutProvider is missing');
    return value;
}
