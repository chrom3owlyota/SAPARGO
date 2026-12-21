import { createContext, useContext, useId, useEffect, useRef, useState, type ReactNode } from 'react';
import { Link, useLocation, useNavigate, useSearchParams, type LinkProps } from 'react-router';
import { query } from '../api';
import { Icon } from '../components/ui';
import { BackLink } from '../components/Back';
import { save, saved, useLanguage } from '../i18n';
import { bindFilterStrip } from './filterStrip';
import { withoutKeys } from './common';

const groups = [
    {
        label: 'work',
        items: [
            ['users', 'users'],
            ['vehicles', 'truck'],
            ['listings', 'megaphone'],
            ['orders', 'inbox'],
            ['statistics', 'stats'],
        ],
    },
    {
        label: 'moderation',
        items: [
            ['complaints', 'warning'],
            ['cancellations', 'history'],
            ['reviews', 'star'],
        ],
    },
    {
        label: 'finance',
        items: [
            ['balances', 'wallet'],
            ['commissions', 'percent'],
            ['promotions', 'promo'],
        ],
    },
    {
        label: 'system',
        items: [
            ['catalog', 'catalog'],
            ['actions', 'list'],
        ],
    },
] as const;
export type AdminTab = (typeof groups)[number]['items'][number][0];
export const adminTabs: readonly AdminTab[] = groups.flatMap((group) => group.items.map(([key]) => key));

export function AdminNavigation({ tab }: { tab: AdminTab }) {
    const { t } = useLanguage();
    const [expanded, setExpanded] = useState(false);
    const [collapsed, setCollapsed] = useState(() => saved('sapargo.admin.sidebar', 'open') === 'closed');
    const toggleLabel = t(collapsed ? 'adminWorkspace.expandMenu' : 'adminWorkspace.collapseMenu');
    return (
        <nav className="aw-nav" aria-label={t('profileUi.admin')} data-collapsed={collapsed}>
            <div className="aw-rail-head">
                <span className="aw-rail-caption">{t('adminWorkspace.work')}</span>
                <button
                    type="button"
                    className="aw-rail-toggle"
                    aria-label={toggleLabel}
                    title={toggleLabel}
                    aria-expanded={!collapsed}
                    aria-controls="admin-sections"
                    onClick={() => {
                        save('sapargo.admin.sidebar', collapsed ? 'open' : 'closed');
                        setCollapsed(!collapsed);
                    }}
                >
                    <Icon name="side-panel" size={18} />
                </button>
            </div>
            <button
                type="button"
                className="aw-menu"
                aria-expanded={expanded}
                aria-controls="admin-sections"
                onClick={() => setExpanded(!expanded)}
            >
                <Icon name="menu" size={18} />
                {t('admin.tabs.' + tab)}
                <Icon name="chevron-down" size={16} />
            </button>
            <div id="admin-sections" className={expanded ? 'is-open' : ''}>
                {groups.map((group) => (
                    <div key={group.label} className="aw-nav-group">
                        <p>{t('adminWorkspace.' + group.label)}</p>
                        {group.items.map(([key, icon]) => (
                            <Link
                                key={key}
                                to={'/admin.html?tab=' + key}
                                aria-current={key === tab ? 'page' : undefined}
                                onClick={() => setExpanded(false)}
                            >
                                <Icon name={icon} size={17} />
                                {t('admin.tabs.' + key)}
                            </Link>
                        ))}
                    </div>
                ))}
            </div>
        </nav>
    );
}

type Origin = { href: string; label: string; previous?: Origin };
const OriginContext = createContext<Origin | undefined>(undefined);
export function AdminLink(props: LinkProps) {
    const origin = useContext(OriginContext);
    return <Link {...props} state={origin ? { adminOrigin: origin } : props.state} />;
}

export function adminListingUrl(type: string, id: string) {
    return query('/admin.html', { tab: 'listings', detailType: type, id });
}

export function FilterTabs({
    label,
    caption = false,
    wrap = false,
    id,
    disabled,
    error,
    options,
    value,
    onChange,
}: {
    label: string;
    caption?: boolean;
    wrap?: boolean;
    id?: string;
    disabled?: boolean;
    error?: string;
    options: readonly (readonly [string, string])[];
    value: string;
    onChange: (value: string) => void;
}) {
    const { t } = useLanguage();
    const strip = useRef<HTMLDivElement>(null);
    useEffect(() => {
        const node = strip.current;
        if (node) return bindFilterStrip(node);
    }, [value, options]);
    return (
        <div className={wrap ? 'aw-filter aw-filter--wrap' : 'aw-filter'}>
            {caption && <span className="aw-filter-label">{label}</span>}
            <div className="aw-tab-frame">
                <div
                    id={id}
                    aria-describedby={error && id ? id + '-error' : undefined}
                    ref={strip}
                    className="aw-tabs"
                    role="group"
                    aria-label={label}
                >
                    {options.map(([key, text]) => (
                        <button
                            key={key}
                            type="button"
                            disabled={disabled}
                            aria-pressed={key === value}
                            onClick={() => onChange(key)}
                        >
                            {text}
                        </button>
                    ))}
                </div>
            </div>
            {error && (
                <span role="alert" id={id && id + '-error'} className="sg-field-error">
                    {t('fieldErrors.' + error)}
                </span>
            )}
        </div>
    );
}
type Facet = {
    key: string;
    label: string;
    value: string;
    options: readonly (readonly [string, string])[];
};

export function FilterFacets({
    groups,
    onChange,
}: {
    groups: Facet[];
    onChange: (key: string, value: string) => void;
}) {
    const { t } = useLanguage();
    const [open, setOpen] = useState('');
    const panelId = useId();
    const toggles = useRef(new Map<string, HTMLButtonElement>());
    const active = groups.find((group) => group.key === open);
    function close(key: string) {
        setOpen('');
        toggles.current.get(key)?.focus({ preventScroll: true });
    }
    return (
        <div
            className="aw-facets"
            // Only catches Escape bubbling up from the facet buttons and panel inside.
            role="presentation"
            onKeyDown={(event) => {
                if (event.key === 'Escape' && open) close(open);
            }}
        >
            <div className="aw-facet-buttons">
                {groups.map((group) => (
                    <div key={group.key} className="aw-facet-group" data-active={Boolean(group.value)}>
                        <button
                            type="button"
                            ref={(element) => {
                                if (element) toggles.current.set(group.key, element);
                                else toggles.current.delete(group.key);
                            }}
                            aria-controls={panelId}
                            aria-expanded={open === group.key}
                            onClick={() => setOpen(open === group.key ? '' : group.key)}
                        >
                            <strong>{group.label}</strong> ·{' '}
                            {group.options.find(([v]) => v === group.value)?.[1] ?? group.value}
                        </button>
                        {group.value && (
                            <button
                                type="button"
                                aria-label={t('adminWorkspace.clearFilter', { name: group.label })}
                                onClick={() => {
                                    close(group.key);
                                    onChange(group.key, '');
                                }}
                            >
                                ×
                            </button>
                        )}
                    </div>
                ))}
            </div>
            <div id={panelId} hidden={!active}>
                {active && (
                    <FilterTabs
                        label={active.label}
                        options={active.options}
                        value={active.value}
                        onChange={(v) => {
                            close(active.key);
                            onChange(active.key, v);
                        }}
                    />
                )}
            </div>
        </div>
    );
}

export function AdminSearch({
    value,
    label,
    onSubmit,
}: {
    value: string;
    label: string;
    onSubmit: (value: string) => void;
}) {
    const [draft, setDraft] = useState(value);
    const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined);
    const submit = useRef(onSubmit);
    useEffect(() => {
        submit.current = onSubmit;
    }, [onSubmit]);
    useEffect(() => {
        setDraft(value);
        return () => clearTimeout(timer.current);
    }, [value]);
    function commit(next: string) {
        clearTimeout(timer.current);
        if (next.trim() !== value) submit.current(next.trim());
    }
    return (
        <form
            className="aw-search"
            role="search"
            onSubmit={(event) => {
                event.preventDefault();
                commit(draft);
            }}
        >
            <button type="submit" aria-label={label}>
                <Icon name="search" size={17} />
            </button>
            <input
                type="search"
                name="q"
                aria-label={label}
                placeholder={label}
                value={draft}
                maxLength={100}
                onChange={(event) => {
                    const next = event.target.value;
                    setDraft(next);
                    clearTimeout(timer.current);
                    timer.current = setTimeout(() => commit(next), 300);
                }}
            />
        </form>
    );
}

type Row = { id: string; kind?: string; title: string; meta?: ReactNode; value?: ReactNode; icon?: string };
const selectionKeys = ['id', 'detailType', 'operation', 'oppage', 'opsize', 'opType', 'from', 'to'];
export function RecordWorkspace<T>({
    tab,
    items,
    row,
    filters,
    footer,
    listState,
    detail,
}: {
    tab: AdminTab;
    items?: T[];
    row: (item: T) => Row;
    filters?: ReactNode;
    footer?: ReactNode;
    listState?: ReactNode;
    detail: (id: string, item: T | undefined, kind: string) => ReactNode;
}) {
    const { t } = useLanguage();
    const [params, setParams] = useSearchParams();
    const navigate = useNavigate();
    const location = useLocation();
    const origin: Origin | undefined = location.state?.adminOrigin;
    const requested = params.get('id');
    const rows = (items ?? []).map((item) => ({ item, ...row(item) }));
    const kind = params.get('detailType') || params.get('type') || '';
    const selected = requested
        ? rows.find((r) => r.id === requested && (!r.kind || !kind || r.kind === kind))
        : rows[0];
    const id = requested || selected?.id;
    const listParams = withoutKeys(params, tab === 'balances' ? selectionKeys : ['id', 'detailType']);
    const listUrl = '/admin.html?' + listParams;
    function url(id: string, kind?: string) {
        const next = new URLSearchParams(listParams);
        next.set('id', id);
        if (kind) next.set('detailType', kind);
        return '/admin.html?' + next;
    }
    const label = t('admin.tabs.' + tab);
    const selectedUrl = selected ? url(selected.id, selected.kind) : '';
    const split = useRef<HTMLDivElement>(null);
    useEffect(() => {
        const node = split.current;
        if (requested || !selectedUrl || !node) return;
        // The mobile preview can be narrow even inside a wide browser window.
        const syncSelection = () => {
            if (getComputedStyle(node).getPropertyValue('--aw-auto-select').trim() === '1') {
                setParams(new URL(selectedUrl, window.location.href).searchParams, {
                    replace: true,
                    state: location.state,
                });
            }
        };
        const observer = new ResizeObserver(syncSelection);
        observer.observe(node);
        return () => observer.disconnect();
    }, [requested, selectedUrl, location.state, setParams]);
    const backLabel =
        tab === 'complaints'
            ? t('adminWorkspace.toComplaint', { id: id?.slice(0, 8) || '' })
            : tab === 'orders' &&
                selected?.item &&
                typeof selected.item === 'object' &&
                'publicId' in selected.item
              ? t('adminWorkspace.toOrder', { id: String(selected.item.publicId) })
              : t('adminWorkspace.returnTo', { name: selected?.title || label });
    const here = id
        ? {
              href: requested ? location.pathname + location.search : selectedUrl,
              label: backLabel,
              previous: origin,
          }
        : undefined;
    const back = origin && (
        <BackLink
            className="aw-back"
            to={origin.href}
            label={origin.label}
            desktopArrowSize={15}
            state={origin.previous ? { adminOrigin: origin.previous } : null}
            onClick={(event) => {
                if (
                    !event.ctrlKey &&
                    !event.metaKey &&
                    !event.shiftKey &&
                    !event.altKey &&
                    event.button === 0
                ) {
                    event.preventDefault();
                    void navigate(-1);
                }
            }}
        />
    );
    return (
        <div ref={split} className={'aw-split' + (requested ? ' has-selection' : '')}>
            <section className="aw-panel aw-list" aria-label={label}>
                {!id && back}
                {filters && <div className="aw-tools">{filters}</div>}
                <h1 className="aw-section-title">{label}</h1>
                {rows.length > 0 ? (
                    <div className="aw-rows">
                        {rows.map((r) => (
                            <Link
                                key={(r.kind || '') + ':' + r.id}
                                className="aw-row"
                                aria-current={selected === r ? 'true' : undefined}
                                to={url(r.id, r.kind)}
                                state={location.state}
                                replace={!!requested || !!origin}
                            >
                                <span className="aw-avatar" aria-hidden="true">
                                    <Icon name={r.icon || 'list'} size={17} />
                                </span>
                                <span className="aw-row-copy">
                                    <strong>{r.title}</strong>
                                    {r.meta && <small>{r.meta}</small>}
                                </span>
                                {r.value && <span className="aw-row-value">{r.value}</span>}
                            </Link>
                        ))}
                    </div>
                ) : (
                    listState
                )}
                {footer}
            </section>
            {id && (
                <section className="aw-panel aw-detail" aria-label={t('adminWorkspace.detail')}>
                    {back}
                    {requested && (
                        <Link className="aw-back aw-list-back" to={listUrl} replace state={location.state}>
                            <Icon name="arrow-left" size={15} />
                            {t('adminWorkspace.toList')}
                        </Link>
                    )}
                    {id && (
                        <OriginContext.Provider value={here}>
                            <div key={(selected?.kind || kind) + ':' + id} className="aw-detail-body">
                                {detail(id, selected?.item, selected?.kind || kind)}
                            </div>
                        </OriginContext.Provider>
                    )}
                </section>
            )}
        </div>
    );
}
