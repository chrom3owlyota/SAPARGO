import { useEffect, useId, useRef, useState, type KeyboardEvent } from 'react';
import { useLanguage } from '../i18n';

export const vehicleColors = [
    { code: 'WHITE', hex: '#FFFFFF' },
    { code: 'BLACK', hex: '#1F1F1F' },
    { code: 'GRAY', hex: '#8A8D91' },
    { code: 'SILVER', hex: '#C4C8CC' },
    { code: 'RED', hex: '#D32F2F' },
    { code: 'BLUE', hex: '#1E4FBF' },
    { code: 'LIGHT_BLUE', hex: '#6EC1F2' },
    { code: 'GREEN', hex: '#2E7D32' },
    { code: 'BEIGE', hex: '#D9C7A3' },
    { code: 'BROWN', hex: '#6D4C30' },
    { code: 'YELLOW', hex: '#F4C430' },
    { code: 'ORANGE', hex: '#F57C00' },
    { code: 'PURPLE', hex: '#7B3FA0' },
    { code: 'BURGUNDY', hex: '#7A1F2B' },
    { code: 'GOLD', hex: '#C9A227' },
];

export function isVehicleColor(value: string | null | undefined) {
    return vehicleColors.some((color) => color.code === value);
}

export function useColorName() {
    const { t } = useLanguage();
    return (value: string | null | undefined) =>
        value && isVehicleColor(value) ? t(`vehicleColor.${value}`) : value || '';
}

function ColorDot({ code }: { code: string }) {
    const color = vehicleColors.find((item) => item.code === code);
    return <span className="color-select__dot" aria-hidden="true" style={{ background: color?.hex }} />;
}

export function ColorSelect({
    id,
    value,
    invalid = false,
    onChange,
}: {
    id: string;
    value: string;
    invalid?: boolean;
    onChange: (value: string) => void;
}) {
    const { t } = useLanguage();
    const listId = useId();
    const box = useRef<HTMLDivElement>(null);
    const [open, setOpen] = useState(false);
    const selected = vehicleColors.findIndex((color) => color.code === value);
    const [active, setActive] = useState(selected < 0 ? 0 : selected);
    const optionId = (index: number) => `${listId}-${vehicleColors[index].code}`;

    useEffect(() => {
        if (!open) return;
        function close(event: MouseEvent) {
            if (box.current && !box.current.contains(event.target as Node)) setOpen(false);
        }
        document.addEventListener('mousedown', close);
        return () => document.removeEventListener('mousedown', close);
    }, [open]);

    useEffect(() => {
        if (open) document.getElementById(optionId(active))?.scrollIntoView?.({ block: 'nearest' });
    }, [open, active]);

    function show() {
        setActive(selected < 0 ? 0 : selected);
        setOpen(true);
    }
    function choose(index: number) {
        onChange(vehicleColors[index].code);
        setOpen(false);
    }
    function keyDown(event: KeyboardEvent<HTMLButtonElement>) {
        const last = vehicleColors.length - 1;
        if (!open) {
            if (['ArrowDown', 'ArrowUp', 'Enter', ' '].includes(event.key)) {
                event.preventDefault();
                show();
            }
            return;
        }
        if (event.key === 'ArrowDown') {
            event.preventDefault();
            setActive(Math.min(active + 1, last));
        } else if (event.key === 'ArrowUp') {
            event.preventDefault();
            setActive(Math.max(active - 1, 0));
        } else if (event.key === 'Home') {
            event.preventDefault();
            setActive(0);
        } else if (event.key === 'End') {
            event.preventDefault();
            setActive(last);
        } else if (event.key === 'Enter' || event.key === ' ') {
            event.preventDefault();
            choose(active);
        } else if (event.key === 'Escape') {
            event.preventDefault();
            setOpen(false);
        } else if (event.key === 'Tab') {
            setOpen(false);
        }
    }

    return (
        <div className="color-select" ref={box}>
            <button
                type="button"
                id={id}
                className="sg-select color-select__button"
                role="combobox"
                aria-haspopup="listbox"
                aria-expanded={open}
                aria-controls={listId}
                aria-activedescendant={open ? optionId(active) : undefined}
                aria-invalid={invalid}
                onClick={() => (open ? setOpen(false) : show())}
                onKeyDown={keyDown}
            >
                {selected < 0 ? (
                    <span className="color-select__placeholder">{t('vehicle.chooseColor')}</span>
                ) : (
                    <>
                        <ColorDot code={value} />
                        <span>{t(`vehicleColor.${value}`)}</span>
                    </>
                )}
            </button>
            {open && (
                <ul className="color-select__list" id={listId} role="listbox" aria-labelledby={id}>
                    {vehicleColors.map((color, index) => (
                        <li
                            key={color.code}
                            id={optionId(index)}
                            role="option"
                            aria-selected={index === selected}
                            className={`color-select__option${index === active ? ' is-active' : ''}`}
                            onMouseDown={(event) => event.preventDefault()}
                            onMouseEnter={() => setActive(index)}
                            onClick={() => choose(index)}
                        >
                            <ColorDot code={color.code} />
                            <span>{t(`vehicleColor.${color.code}`)}</span>
                        </li>
                    ))}
                </ul>
            )}
        </div>
    );
}
