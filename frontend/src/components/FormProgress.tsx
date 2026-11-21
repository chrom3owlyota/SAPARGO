import { useEffect, useRef, useState } from 'react';
import { useLanguage } from '../i18n';

export function FormProgress({ formId, steps }: { formId: string; steps: string[] }) {
    const { t } = useLanguage();
    const [active, setActive] = useState(0);
    const progress = useRef<HTMLDivElement>(null);
    useEffect(() => {
        const form = document.getElementById(formId);
        if (!form) return;
        let frame = 0;
        const measure = () => {
            frame = 0;
            const header = document.querySelector('.sg-header')?.getBoundingClientRect().bottom || 0;
            const sections = [...form.querySelectorAll<HTMLElement>('[data-form-step]')];
            const height = progress.current?.getBoundingClientRect().height || 0;
            document.documentElement.style.setProperty('--sg-scroll-progress', `${height}px`);
            const line = header + height + 48;
            let index = 0;
            sections.forEach((section, next) => {
                if (section.getBoundingClientRect().top <= line) index = next;
            });
            setActive(index);
        };
        const schedule = () => {
            if (!frame) frame = requestAnimationFrame(measure);
        };
        const observer = new ResizeObserver(schedule);
        observer.observe(form);
        if (progress.current) observer.observe(progress.current);
        window.addEventListener('scroll', schedule, { passive: true });
        window.addEventListener('resize', schedule);
        measure();
        return () => {
            cancelAnimationFrame(frame);
            observer.disconnect();
            document.documentElement.style.removeProperty('--sg-scroll-progress');
            window.removeEventListener('scroll', schedule);
            window.removeEventListener('resize', schedule);
        };
    }, [formId]);
    return (
        <div ref={progress} className="form-progress" aria-label={t('create.steps.progress')}>
            <ol className="form-progress__track">
                {steps.map((step, index) => (
                    <li
                        key={step}
                        className={index <= active ? 'is-reached' : ''}
                        aria-current={index === active ? 'step' : undefined}
                    >
                        <span className="sg-visually-hidden">{t(step)}</span>
                    </li>
                ))}
            </ol>
            <div className="form-progress__caption">
                <span>{t(steps[active] || steps[0])}</span>
                <span>
                    {active + 1} / {steps.length}
                </span>
            </div>
            <p className="create-scroll-hint">{t('create.steps.scrollHint')}</p>
        </div>
    );
}
