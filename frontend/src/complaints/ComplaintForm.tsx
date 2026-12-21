import { PublicId } from '../components/PublicId';
import { useRef, useState, type FormEvent } from 'react';
import { useQuery, useQueryClient } from '@tanstack/react-query';
import { useNavigate, useSearchParams } from 'react-router';
import { useSession } from '../session';
import { locales, useLanguage } from '../i18n';
import { request, allPages } from '../api';
import { Field, FormError, State } from '../components/ui';
import { PhotoPicker } from '../components/PhotoPicker';
import { reasons, type Complaint } from './ComplaintDetails';
import type { OrderRow } from '../admin/types';
import { withSectionReturn } from '../navigation/sectionReturn';

export function ComplaintForm() {
    const { account } = useSession();
    const { t, language } = useLanguage();
    const navigate = useNavigate();
    const cache = useQueryClient();
    const orders = useQuery({
        queryKey: ['complaints', account?.id, 'eligible'],
        queryFn: ({ signal }) =>
            allPages<OrderRow & { departureAt: string | null; date: string | null; createdAt: string }>(
                '/api/complaints/orders',
                {},
                signal,
            ),
    });
    const [params] = useSearchParams();
    const [orderKey, setOrderKey] = useState(
        params.has('orderType') && params.has('orderId')
            ? params.get('orderType') + ':' + params.get('orderId')
            : '',
    );
    const [reason, setReason] = useState('');
    const [description, setDescription] = useState('');
    const [files, setFiles] = useState<File[]>([]);
    const [error, setError] = useState<unknown>();
    const [busy, setBusy] = useState(false);
    const lock = useRef(false);
    const selected = orders.data?.find((o) => o.type + ':' + o.id === orderKey);
    async function submit(event: FormEvent) {
        event.preventDefault();
        if (lock.current || !selected || !reason || !description.trim()) return;
        lock.current = true;
        setBusy(true);
        setError(undefined);
        try {
            const item = {
                orderType: selected.type,
                orderId: selected.id,
                reason,
                description: description.trim(),
            };
            const form = new FormData();
            form.append('complaint', new Blob([JSON.stringify(item)], { type: 'application/json' }));
            files.forEach((file) => form.append('files', file));
            const complaint = await request<Complaint>('/api/complaints', {
                method: 'POST',
                body: files.length ? form : item,
            });
            await cache.invalidateQueries({ queryKey: ['complaints'] });
            void navigate(withSectionReturn('/complaints.html?id=' + complaint.id, params), {
                replace: true,
            });
        } catch (e) {
            setError(e);
        } finally {
            lock.current = false;
            setBusy(false);
        }
    }
    if (orders.isPending) return <State />;
    if (orders.isError) return <State state="error" retry={() => void orders.refetch()} />;
    if (!orders.data.length) return <State state="empty" title="complaints.noOrders" />;
    return (
        <form className="sg-card integration-card sg-form complaint-form" onSubmit={submit}>
            <Field id="complaint-order" label="complaints.order">
                <select
                    id="complaint-order"
                    className="sg-select"
                    required
                    value={selected ? orderKey : ''}
                    onChange={(e) => setOrderKey(e.target.value)}
                >
                    <option value="">{t('common.choose')}</option>
                    {orders.data.map((o) => {
                        const key = o.type + ':' + o.id;
                        const person = o.customer.id === account?.id ? o.driver : o.customer;
                        const date = new Date(o.departureAt || o.date || o.createdAt).toLocaleDateString(
                            locales[language],
                            { timeZone: 'Asia/Bishkek' },
                        );
                        return (
                            <option key={key} value={key}>
                                {[
                                    `#${o.publicId}`,
                                    t('admin.kinds.' + o.type),
                                    [o.from, o.to].filter(Boolean).join(' → '),
                                    person.name,
                                    date,
                                ].join(' · ')}
                            </option>
                        );
                    })}
                </select>
            </Field>
            {selected && <PublicId value={selected.publicId} />}
            <Field id="complaint-reason" label="complaints.reason">
                <select
                    id="complaint-reason"
                    className="sg-select"
                    required
                    value={reason}
                    onChange={(e) => setReason(e.target.value)}
                >
                    <option value="">{t('common.choose')}</option>
                    {reasons.map((r) => (
                        <option key={r} value={r}>
                            {t('complaints.reasons.' + r)}
                        </option>
                    ))}
                </select>
            </Field>
            <Field id="complaint-description" label="complaints.description">
                <textarea
                    id="complaint-description"
                    className="sg-textarea"
                    maxLength={1000}
                    required
                    value={description}
                    onChange={(e) => setDescription(e.target.value)}
                />
            </Field>
            <PhotoPicker onChange={setFiles} disabled={busy} />
            <FormError error={error} />
            <button
                type="submit"
                className="sg-btn sg-btn--primary"
                disabled={busy || !selected || !reason || !description.trim()}
            >
                {t('complaints.send')}
            </button>
        </form>
    );
}
