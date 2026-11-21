import { useState } from 'react';
import { addDays, bishkekNow, validDate } from '../components/DateInput';
import { today } from '../components/ui';
import { useLanguage } from '../i18n';
import { AdminDate } from './AdminDate';
import { FilterTabs } from './Workspace';

export function validDeadline(value: string) {
    const [date, time] = value.split('T');
    return (
        validDate(date) &&
        /^([01]\d|2[0-3]):[0-5]\d$/.test(time ?? '') &&
        Date.parse(value + ':00+06:00') > Date.now()
    );
}
export function RestrictionTerm({
    id,
    until,
    permanent,
    disabled,
    onUntil,
    onPermanent,
}: {
    id: string;
    until: string;
    permanent: boolean;
    disabled: boolean;
    onUntil: (value: string) => void;
    onPermanent: (permanent: boolean) => void;
}) {
    const { t } = useLanguage();
    const [preset, setPreset] = useState('until');
    const [date, time = ''] = until.split('T');
    const incompleteTime = time.length > 0 && !/^([01]\d|2[0-3]):[0-5]\d$/.test(time);
    return (
        <>
            <FilterTabs
                caption
                label={t('adminWorkspace.term')}
                value={permanent ? 'permanent' : until ? preset : 'until'}
                disabled={disabled}
                options={[
                    ['until', t('adminWorkspace.untilDate')],
                    ['day', t('adminWorkspace.oneDay')],
                    ['week', t('adminWorkspace.oneWeek')],
                    ['permanent', t('moderation.permanent')],
                ]}
                onChange={(key) => {
                    onPermanent(key === 'permanent');
                    setPreset(key);
                    if (key === 'day' || key === 'week')
                        onUntil(addDays(today(), key === 'day' ? 1 : 7) + 'T' + bishkekNow());
                }}
            />
            {!permanent && (
                <fieldset className="aw-deadline">
                    <legend>{t('moderation.until')}</legend>
                    <div className="aw-dates">
                        <AdminDate
                            id={id}
                            label={t('fields.date')}
                            min={today()}
                            value={date}
                            disabled={disabled}
                            onChange={(next) => {
                                setPreset('until');
                                onUntil(next + 'T' + time);
                            }}
                        />
                        <div className="aw-clock">
                            <label htmlFor={id + '-time'}>{t('fields.time')}</label>
                            <input
                                id={id + '-time'}
                                className="sg-input"
                                type="text"
                                inputMode="numeric"
                                maxLength={5}
                                placeholder="00:00"
                                value={time}
                                disabled={disabled}
                                aria-invalid={time.length === 5 && incompleteTime}
                                onChange={(e) => {
                                    const digits = e.target.value.replace(/\D/g, '').slice(0, 4);
                                    setPreset('until');
                                    onUntil(
                                        date +
                                            'T' +
                                            [digits.slice(0, 2), digits.slice(2)].filter(Boolean).join(':'),
                                    );
                                }}
                            />
                        </div>
                    </div>
                    {time.length === 5 && incompleteTime && (
                        <p className="sg-field-error">{t('fieldErrors.invalid')}</p>
                    )}
                    {validDate(date) && time.length === 5 && !incompleteTime && !validDeadline(until) && (
                        <p className="sg-field-error">{t('fieldErrors.must_be_future')}</p>
                    )}
                </fieldset>
            )}
        </>
    );
}
