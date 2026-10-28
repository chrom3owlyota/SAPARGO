import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Contacts as ContactsData } from '../types';
import { Icon, State } from './ui';

export function Contacts({ path }: { path: string }) {
    const { account } = useSession();
    const { t } = useLanguage();
    const [open, setOpen] = useState(false);
    const data = useQuery({
        queryKey: ['contacts', account?.id, path],
        queryFn: ({ signal }) => request<ContactsData>(path, { signal }),
        enabled: open && !!account,
        staleTime: 0,
        gcTime: 0,
        retry: false,
    });
    if (!open)
        return (
            <button className="sg-btn sg-btn--outline sg-btn--sm" onClick={() => setOpen(true)}>
                <Icon name="phone" size={18} />
                {t('details.contacts.show')}
            </button>
        );
    if (data.isPending) return <State />;
    if (data.isError) return <State state="error" retry={() => void data.refetch()} />;
    const driver = data.data.client.id === account?.id;
    const other = driver ? data.data.driver : data.data.client;
    return (
        <dl className="details-contacts__list">
            <div>
                <dt>{t(driver ? 'details.contacts.driver' : 'details.contacts.client')}</dt>
                <dd>{other.name}</dd>
            </div>
            <div>
                <dt>{t('fields.phone')}</dt>
                <dd>
                    <a className="sg-btn sg-btn--outline sg-btn--sm" href={`tel:${other.phone}`}>
                        <Icon name="phone" size={18} />
                        {other.phone}
                    </a>
                </dd>
            </div>
            {data.data.licensePlate && (
                <div>
                    <dt>{t('vehicle.fields.licensePlate')}</dt>
                    <dd>{data.data.licensePlate}</dd>
                </div>
            )}
        </dl>
    );
}
