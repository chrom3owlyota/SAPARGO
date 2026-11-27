import { useEffect, useRef, useState } from 'react';
import { useLanguage } from '../i18n';
import type { AnimalRecipientType } from '../types';

export function RecipientChoice({
    id,
    value,
    onChange,
    prefix,
    invalid,
}: {
    id: string;
    value: AnimalRecipientType;
    onChange: (value: AnimalRecipientType) => void;
    prefix: string;
    invalid: boolean;
}) {
    const { t } = useLanguage();
    const wrapper = useRef<HTMLDivElement>(null);
    const button = useRef<HTMLButtonElement>(null);
    const [open, setOpen] = useState(false);
    const [above, setAbove] = useState(false);
    const [active, setActive] = useState(0);
    const choices = ['SENDER', 'OTHER'] as const;
    useEffect(() => {
        if (!open) return;
        const rect = button.current!.getBoundingClientRect();
        setAbove(window.innerHeight - rect.bottom < 130 && rect.top > 130);
        const outside = (event: PointerEvent) => {
            if (!wrapper.current?.contains(event.target as Node)) setOpen(false);
        };
        document.addEventListener('pointerdown', outside);
        return () => document.removeEventListener('pointerdown', outside);
    }, [open]);
    const label = (choice: AnimalRecipientType) =>
        t(`${prefix}.${choice === 'SENDER' ? 'senderOption' : 'other'}`);
    function choose(choice: AnimalRecipientType) {
        onChange(choice);
        setOpen(false);
        button.current?.focus();
    }
    return (
        <div
            className="recipient-choice"
            ref={wrapper}
            onBlur={(event) => {
                if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false);
            }}
        >
            <button
                ref={button}
                id={id}
                type="button"
                className="sg-select recipient-choice__button"
                role="combobox"
                aria-label={t(`${prefix}.who`)}
                aria-expanded={open}
                aria-controls={`${id}-options`}
                aria-haspopup="listbox"
                aria-invalid={invalid}
                aria-activedescendant={open ? `${id}-option-${active}` : undefined}
                onClick={() => {
                    setActive(choices.indexOf(value));
                    setOpen(!open);
                }}
                onKeyDown={(event) => {
                    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
                        event.preventDefault();
                        setOpen(true);
                        setActive((index) => (index + 1) % 2);
                    } else if (open && (event.key === 'Enter' || event.key === ' ')) {
                        event.preventDefault();
                        choose(choices[active]);
                    } else if (event.key === 'Escape') {
                        event.preventDefault();
                        event.stopPropagation();
                        setOpen(false);
                    }
                }}
            >
                {label(value)}
            </button>
            {open && (
                <div
                    id={`${id}-options`}
                    role="listbox"
                    aria-label={t(`${prefix}.who`)}
                    className={`recipient-choice__options${above ? ' recipient-choice__options--above' : ''}`}
                >
                    {choices.map((choice, index) => (
                        <button
                            type="button"
                            key={choice}
                            id={`${id}-option-${index}`}
                            role="option"
                            aria-selected={active === index}
                            tabIndex={-1}
                            onMouseDown={(event) => event.preventDefault()}
                            onClick={() => choose(choice)}
                        >
                            {label(choice)}
                        </button>
                    ))}
                </div>
            )}
        </div>
    );
}
