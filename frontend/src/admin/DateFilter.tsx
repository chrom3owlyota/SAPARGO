import { useState } from 'react';
import { addDays } from '../components/DateInput';
import { Field, today } from '../components/ui';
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
                <div className="aw-dates">
                    <label>
                        {range ? t('adminBalances.from') : label}
                        <input
                            className="sg-input"
                            type="date"
                            max={end || undefined}
                            value={start}
                            onChange={(e) => onChange(e.target.value, end ?? '')}
                        />
                    </label>
                    {range && (
                        <Field
                            id="operation-to"
                            label="adminBalances.to"
                            error={start && end && start > end ? 'invalid' : undefined}
                        >
                            <input
                                id="operation-to"
                                className="sg-input"
                                type="date"
                                min={start || undefined}
                                value={end}
                                onChange={(e) => onChange(start, e.target.value)}
                            />
                        </Field>
                    )}
                </div>
            )}
        </div>
    );
}
