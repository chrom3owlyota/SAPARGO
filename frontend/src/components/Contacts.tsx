import { formatPlate } from './licensePlate';
import { AnimalRecipientDetails } from './AnimalRecipient';
import { useState } from 'react';
import { useQuery } from '@tanstack/react-query';
import { request } from '../api';
import { useSession } from '../session';
import { useLanguage } from '../i18n';
import type { Contacts as ContactsData } from '../types';
import { Icon, State } from './ui';
import { normalizePhone, validPhone } from './PhoneField';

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
    const viewingDriver = data.data.client.id === account?.id;
    const other = viewingDriver ? data.data.driver : data.data.client;
    const phone = normalizePhone(other.phone || '');
    const hasPhone = validPhone(phone);
    const telegram = other.telegramContact || (hasPhone ? phone : '');
    const methods = hasPhone
        ? [
              { icon: 'phone', label: 'contacts.call', href: `tel:${phone}` },
              { icon: 'whatsapp', label: 'contactMethod.WHATSAPP', href: `https://wa.me/${phone.slice(1)}` },
          ]
        : [];
    if (telegram) {
        methods.push({
            icon: 'telegram',
            label: 'contactMethod.TELEGRAM',
            href: `https://t.me/${telegram.replace(/^@/, '')}`,
        });
    }
    return (
        <dl className="details-contacts__list">
            <div>
                <dt>
                    {t(
                        viewingDriver
                            ? 'details.contacts.driver'
                            : data.data.recipient
                              ? 'animalRecipient.senderContact'
                              : 'details.contacts.client',
                    )}
                </dt>
                <dd>{other.name}</dd>
            </div>
            {other.contactMethod && (
                <div>
                    <dt>{t('fields.contactMethod')}</dt>
                    <dd>{t(`contactMethod.${other.contactMethod}`)}</dd>
                </div>
            )}
            <div>
                <dt>{t('fields.phone')}</dt>
                <dd>
                    <span>{other.phone}</span>
                    {methods.length > 0 && (
                        <div className="contact-actions" aria-label={t('fields.contactMethod')}>
                            {methods.map((method) => (
                                <a
                                    className="contact-action"
                                    key={method.icon}
                                    href={method.href}
                                    target={method.icon === 'phone' ? undefined : '_blank'}
                                    rel={method.icon === 'phone' ? undefined : 'noopener noreferrer'}
                                >
                                    <span className="contact-action__icon">
                                        <Icon name={method.icon} size={24} />
                                    </span>
                                    <span>{t(method.label)}</span>
                                </a>
                            ))}
                        </div>
                    )}
                </dd>
            </div>
            {data.data.recipient && (
                <div>
                    <dt>{t('animalRecipient.title')}</dt>
                    <dd>
                        <AnimalRecipientDetails recipient={data.data.recipient} />
                    </dd>
                </div>
            )}
            {data.data.licensePlate && (
                <div>
                    <dt>{t('vehicle.fields.licensePlate')}</dt>
                    <dd>{formatPlate(data.data.licensePlate)}</dd>
                </div>
            )}
        </dl>
    );
}
