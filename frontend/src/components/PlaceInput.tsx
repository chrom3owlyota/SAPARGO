import { useEffect, useId, useRef, useState } from 'react';
import { request, query } from '../api';
import { useLanguage } from '../i18n';
import type { Place } from '../types';
import { Icon } from './ui';

export interface PlaceValue {
    text: string;
    place: Place | null;
}
export const emptyPlace = (): PlaceValue => ({ text: '', place: null });
const same = (text = '') => text.trim().toLocaleLowerCase().replace(/ё/g, 'е');
export function placeArea(place: Place, items: Place[]) {
    if (!place.type || !place.area) return '';
    const settlement = place.type === 'CITY' || place.type === 'VILLAGE';
    const repeated = items.some(
        (item) => item !== place && item.type === place.type && same(item.name) === same(place.name),
    );
    return settlement && !repeated ? '' : place.area;
}
export function PlaceInput({
    id,
    value,
    onChange,
    error,
    required = false,
}: {
    id: string;
    value: PlaceValue;
    onChange: (value: PlaceValue) => void;
    error?: string;
    required?: boolean;
}) {
    const { language, t } = useLanguage();
    const listId = useId();
    const input = useRef<HTMLInputElement>(null);
    const wrapper = useRef<HTMLDivElement>(null);
    const [focused, setFocused] = useState(false);
    const [items, setItems] = useState<Place[]>([]);
    const [status, setStatus] = useState('');
    const [active, setActive] = useState(-1);
    const [attempt, setAttempt] = useState(0);
    const [manual, setManual] = useState(false);
    const [dismissed, setDismissed] = useState(false);
    const [composing, setComposing] = useState(false);
    const [above, setAbove] = useState(false);
    const [height, setHeight] = useState(300);
    const open =
        focused &&
        !dismissed &&
        !value.place &&
        value.text.trim().length >= 2 &&
        (items.length > 0 || !!status);
    useEffect(() => {
        setItems([]);
        setStatus('');
        setActive(-1);
        if (!focused || dismissed || value.place || value.text.trim().length < 2 || composing) return;
        const controller = new AbortController();
        const timer = window.setTimeout(
            async () => {
                setStatus('places.loading');
                try {
                    const result = await request<{ items: Place[] }>(
                        query('/api/maps/places', { q: value.text.trim(), language, suggest: !manual }),
                        { signal: controller.signal },
                    );
                    if (controller.signal.aborted) return;
                    setItems(result.items);
                    setStatus(result.items.length ? '' : 'places.notFound');
                } catch (error) {
                    if (!controller.signal.aborted)
                        setStatus(
                            error instanceof Error && error.message === 'map_rate_limited'
                                ? 'places.rateLimited'
                                : 'places.error',
                        );
                }
            },
            manual ? 0 : 300,
        );
        return () => {
            clearTimeout(timer);
            controller.abort();
        };
    }, [value.text, value.place, language, focused, attempt, manual, dismissed, composing]);
    useEffect(() => {
        if (!open || !wrapper.current) return;
        const rect = wrapper.current.getBoundingClientRect();
        const viewport = window.visualViewport;
        const top = viewport?.offsetTop || 0;
        const below = top + (viewport?.height || innerHeight) - rect.bottom;
        const spaceAbove = rect.top - top;
        const up = below < 180 && spaceAbove > below;
        setAbove(up);
        setHeight(Math.max(96, Math.min(300, (up ? spaceAbove : below) - 12)));
    }, [open, items]);
    useEffect(() => {
        if (active >= 0) document.getElementById(`${listId}-${active}`)?.scrollIntoView({ block: 'nearest' });
    }, [active, listId]);
    function choose(place: Place) {
        onChange({ text: place.label, place });
        setDismissed(true);
        input.current?.focus();
    }
    return (
        <div
            ref={wrapper}
            className="sg-place-input"
            onBlur={(event) => {
                if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false);
            }}
        >
            <div className="sg-input-icon">
                <Icon name="pin" size={20} />
                <input
                    ref={input}
                    className="sg-input"
                    id={id}
                    name={id}
                    value={value.text}
                    autoComplete="off"
                    maxLength={200}
                    required={required}
                    placeholder={t('search.placePlaceholder')}
                    role="combobox"
                    aria-autocomplete="list"
                    aria-expanded={open}
                    aria-controls={listId}
                    aria-activedescendant={active >= 0 ? `${listId}-${active}` : undefined}
                    aria-invalid={!!error}
                    aria-describedby={error ? `${id}-error` : undefined}
                    onFocus={() => {
                        setFocused(true);
                        setDismissed(false);
                    }}
                    onCompositionStart={() => setComposing(true)}
                    onCompositionEnd={() => setComposing(false)}
                    onChange={(event) => {
                        onChange({ text: event.target.value, place: null });
                        setDismissed(false);
                        setManual(false);
                    }}
                    onKeyDown={(event) => {
                        if (event.nativeEvent.isComposing) return;
                        if (event.key === 'Escape') {
                            setDismissed(true);
                            if (open) {
                                event.preventDefault();
                                event.stopPropagation();
                            }
                        } else if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
                            event.preventDefault();
                            setDismissed(false);
                            if (items.length)
                                setActive((index) =>
                                    index < 0
                                        ? event.key === 'ArrowDown'
                                            ? 0
                                            : items.length - 1
                                        : (index + (event.key === 'ArrowDown' ? 1 : -1) + items.length) %
                                          items.length,
                                );
                        } else if (event.key === 'Enter' && !value.place) {
                            event.preventDefault();
                            if (active >= 0 && items[active]) choose(items[active]);
                            else {
                                setDismissed(false);
                                setAttempt(attempt + 1);
                            }
                        }
                    }}
                />
            </div>
            {open && (
                <div
                    className={`sg-place-search${above ? ' sg-place-search--above' : ''}`}
                    style={{ maxHeight: height }}
                >
                    {status && (
                        <div className="sg-place-status" role="status">
                            {t(status, { query: value.text })}
                        </div>
                    )}
                    <ul
                        className="sg-place-results"
                        id={listId}
                        role="listbox"
                        aria-label={t('places.suggestions')}
                    >
                        {items.map((place, index) => (
                            <li
                                key={`${place.localityKey}-${place.latitude}-${place.longitude}-${index}`}
                                role="presentation"
                            >
                                <button
                                    className="sg-place-choice"
                                    type="button"
                                    role="option"
                                    aria-selected={active === index}
                                    id={`${listId}-${index}`}
                                    tabIndex={-1}
                                    onMouseDown={(event) => event.preventDefault()}
                                    onClick={() => choose(place)}
                                >
                                    {place.type && place.name ? (
                                        <>
                                            <span className="sg-place-choice__title">
                                                <span className="sg-place-choice__name">{place.name}</span>
                                                <span className="sg-place-choice__type">
                                                    {' · '}
                                                    {t(`places.types.${place.type}`)}
                                                </span>
                                            </span>
                                            {placeArea(place, items) && (
                                                <span className="sg-place-choice__area">
                                                    {placeArea(place, items)}
                                                </span>
                                            )}
                                        </>
                                    ) : (
                                        place.label
                                    )}
                                </button>
                            </li>
                        ))}
                    </ul>
                    {status && status !== 'places.loading' && (
                        <button
                            type="button"
                            className="sg-link-btn"
                            onMouseDown={(event) => event.preventDefault()}
                            onClick={() => {
                                setManual(true);
                                setAttempt(attempt + 1);
                            }}
                        >
                            {t('places.search')}
                        </button>
                    )}
                    <a
                        className="sg-place-credit"
                        href="https://www.openstreetmap.org/copyright"
                        target="_blank"
                        rel="noopener"
                    >
                        © OpenStreetMap
                    </a>
                </div>
            )}
        </div>
    );
}
