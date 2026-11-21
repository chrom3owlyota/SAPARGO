import { AdminDate } from './AdminDate';
import { useId, useState } from 'react';
import { addDays, validDate } from '../components/DateInput';
import { today } from '../components/ui';
import { useLanguage } from '../i18n';
import { FilterTabs } from './Workspace';

export function DateFilter({
    label,
    start,
    end,
    onChange,
}: {
    label: string;
    start: string;
    end?: string;
    onChange: (start: string, end: string) => void;
}) {
    const { t } = useLanguage();
    const [editing, setEditing] = useState(false);
    const day = today();
    const range = end !== undefined;
    const presets = [
        { key: 'all', label: t('statistics.all'), start: '', end: '' },
        { key: 'today', label: t('date.today'), start: day, end: range ? day : '' },
        ...(range
            ? [7, 30].map((days) => ({
                  key: days + 'd',
                  label: t('statistics.' + days + 'd'),
                  start: addDays(day, 1 - days),
                  end: day,
              }))
            : [{ key: 'yesterday', label: t('date.yesterday'), start: addDays(day, -1), end: '' }]),
    ];
    const matching = presets.find((p) => p.start === start && p.end === (end ?? ''));
    const selected = editing ? 'custom' : (matching?.key ?? 'custom');
    return (
        <div className="aw-date-filter">
            <FilterTabs
                caption
                label={label}
                value={selected}
                options={[
                    ...presets.map((p) => [p.key, p.label] as const),
                    ['custom', t(range ? 'statistics.custom' : 'adminWorkspace.customDay')],
                ]}
                onChange={(key) => {
                    setEditing(key === 'custom');
                    const preset = presets.find((p) => p.key === key);
                    if (preset) onChange(preset.start, preset.end);
                }}
            />
            {selected === 'custom' && (
                <CustomDateFilter label={label} start={start} end={end} onChange={onChange} />
            )}
        </div>
    );
}

function CustomDateFilter({
    label,
    start,
    end,
    onChange,
}: {
    label: string;
    start: string;
    end?: string;
    onChange: (start: string, end: string) => void;
}) {
    const { t } = useLanguage();
    const id = useId();
    const [draft, setDraft] = useState({ start, end: end ?? '' });
    const [source, setSource] = useState({ start, end });
    if (source.start !== start || source.end !== end) {
        setSource({ start, end });
        setDraft({ start, end: end ?? '' });
    }
    function change(next: typeof draft) {
        setDraft(next);
        if (
            (!next.start || validDate(next.start)) &&
            (!next.end || validDate(next.end)) &&
            (!next.start || !next.end || next.start <= next.end)
        )
            onChange(next.start, next.end);
    }
    return (
        <div className="aw-dates">
            <AdminDate
                id={id}
                label={end === undefined ? label : t('adminBalances.from')}
                hideLabel={end === undefined}
                max={validDate(draft.end) ? draft.end : undefined}
                value={draft.start}
                onChange={(start) => change({ ...draft, start })}
            />
            {end !== undefined && (
                <AdminDate
                    id={id + '-end'}
                    label={t('adminBalances.to')}
                    min={validDate(draft.start) ? draft.start : undefined}
                    value={draft.end}
                    onChange={(end) => change({ ...draft, end })}
                />
            )}
        </div>
    );
}
